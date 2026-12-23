package com.cloudoptima.ingestion;

import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.normalizer.impl.CanonicalDataNormalizerImpl;
import com.cloudoptima.ingestion.repository.IngestionCheckpointRepository;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.IngestionHistoryService;
import com.cloudoptima.ingestion.service.impl.IngestionServiceImpl;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class IngestionServiceIdempotencyTest {

    @Test
    void twoDaysInSameMonthProduceOneUpdatedRecordAndTwoMonthsProduceTwoRecords() {
        Map<String, NormalizedResourceRecord> store = new LinkedHashMap<>();

        NormalizedResourceRepository resourceRepository = mock(NormalizedResourceRepository.class);
        when(resourceRepository.findByIdempotencyKey(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(store.get(inv.getArgument(0))));
        when(resourceRepository.save(any(NormalizedResourceRecord.class)))
                .thenAnswer(inv -> {
                    NormalizedResourceRecord rec = inv.getArgument(0);
                    if (rec.getId() == null) {
                        rec.setId((long) (store.size() + 1));
                    }
                    store.put(rec.getIdempotencyKey(), rec);
                    return rec;
                });

        IngestionCheckpointRepository checkpointRepository = mock(IngestionCheckpointRepository.class);
        IngestionKafkaProducer kafkaProducer = mock(IngestionKafkaProducer.class);
        IngestionRabbitProducer rabbitProducer = mock(IngestionRabbitProducer.class);
        IngestionHistoryService historyService = mock(IngestionHistoryService.class);

        // Day 1 of December 2026
        IngestionServiceImpl decDay5Service = new IngestionServiceImpl(
                List.of(),
                new CanonicalDataNormalizerImpl(Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC)),
                resourceRepository,
                checkpointRepository,
                kafkaProducer,
                rabbitProducer,
                historyService
        );

        RawCloudBillingDto dec5Payload = RawCloudBillingDto.builder()
                .externalResourceId("i-0a91f8c2e31b40123")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.2xlarge")
                .region("eu-west-3")
                .costAmount(100.0)
                .usageAmount(120.0)
                .usageUnit("Hours")
                .cpuPercent(10.0)
                .memoryPercent(20.0)
                .storageGb(100.0)
                .attached(true)
                .checkpointToken("aws-chk-dec-05")
                .build();

        NormalizedResourceRecord first = decDay5Service.ingestSinglePayload(dec5Payload);

        // Day 2 of December 2026 (same UTC month -> must update existing record, no duplicate, no 2nd Kafka event)
        IngestionServiceImpl decDay20Service = new IngestionServiceImpl(
                List.of(),
                new CanonicalDataNormalizerImpl(Clock.fixed(Instant.parse("2026-12-20T15:30:00Z"), ZoneOffset.UTC)),
                resourceRepository,
                checkpointRepository,
                kafkaProducer,
                rabbitProducer,
                historyService
        );

        RawCloudBillingDto dec20Payload = RawCloudBillingDto.builder()
                .externalResourceId("i-0a91f8c2e31b40123")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.2xlarge")
                .region("eu-west-3")
                .costAmount(275.5)
                .usageAmount(480.0)
                .usageUnit("Hours")
                .cpuPercent(32.5)
                .memoryPercent(45.0)
                .storageGb(150.0)
                .attached(true)
                .checkpointToken("aws-chk-dec-20")
                .build();

        NormalizedResourceRecord updated = decDay20Service.ingestSinglePayload(dec20Payload);

        assertEquals(1, store.size(), "Two days in the same UTC month must keep a single record");
        assertEquals(first.getId(), updated.getId());
        assertEquals(first.getIdempotencyKey(), updated.getIdempotencyKey());
        assertEquals(275.5, updated.getBillingAmount());
        assertEquals(480.0, updated.getUsageQuantity());
        assertEquals(32.5, updated.getCpuUtilization());
        assertEquals(45.0, updated.getMemoryUtilization());
        assertEquals(150.0, updated.getStorageGb());
        assertEquals("aws-chk-dec-20", updated.getCheckpointToken());
        verify(kafkaProducer, times(1)).publishNormalizedCostEvent(any());

        // Different UTC month (January 2027 -> must create a second record and publish a 2nd Kafka event)
        IngestionServiceImpl janDay5Service = new IngestionServiceImpl(
                List.of(),
                new CanonicalDataNormalizerImpl(Clock.fixed(Instant.parse("2027-01-05T08:00:00Z"), ZoneOffset.UTC)),
                resourceRepository,
                checkpointRepository,
                kafkaProducer,
                rabbitProducer,
                historyService
        );

        RawCloudBillingDto jan5Payload = RawCloudBillingDto.builder()
                .externalResourceId("i-0a91f8c2e31b40123")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.2xlarge")
                .region("eu-west-3")
                .costAmount(95.0)
                .usageAmount(110.0)
                .usageUnit("Hours")
                .cpuPercent(12.0)
                .memoryPercent(22.0)
                .storageGb(150.0)
                .attached(true)
                .checkpointToken("aws-chk-jan-05")
                .build();

        NormalizedResourceRecord nextMonth = janDay5Service.ingestSinglePayload(jan5Payload);

        assertEquals(2, store.size(), "Two different UTC months must create two distinct records");
        assertNotEquals(first.getIdempotencyKey(), nextMonth.getIdempotencyKey());
        assertNotEquals(first.getId(), nextMonth.getId());
        verify(kafkaProducer, times(2)).publishNormalizedCostEvent(any());
    }
}
