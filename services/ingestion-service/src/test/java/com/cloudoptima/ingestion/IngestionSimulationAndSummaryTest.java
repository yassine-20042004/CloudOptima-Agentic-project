package com.cloudoptima.ingestion;

import com.cloudoptima.ingestion.connector.impl.AwsBillingConnectorImpl;
import com.cloudoptima.ingestion.connector.impl.AzureBillingConnectorImpl;
import com.cloudoptima.ingestion.dto.IngestionSummaryResponse;
import com.cloudoptima.ingestion.dto.NormalizedCostEvent;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.exception.GlobalExceptionHandler;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.exception.ResourceNotFoundException;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.model.ResourceType;
import com.cloudoptima.ingestion.normalizer.impl.CanonicalDataNormalizerImpl;
import com.cloudoptima.ingestion.repository.IngestionCheckpointRepository;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.IngestionHistoryService;
import com.cloudoptima.ingestion.service.impl.IngestionServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IngestionSimulationAndSummaryTest {

    @Test
    void awsAndAzureConnectorsReturnRealisticMultiTeamVariedResources() {
        AwsBillingConnectorImpl aws = new AwsBillingConnectorImpl();
        AzureBillingConnectorImpl azure = new AzureBillingConnectorImpl();
        CanonicalDataNormalizerImpl normalizer = new CanonicalDataNormalizerImpl();

        List<RawCloudBillingDto> awsRecords = aws.fetchBillingAndMetrics("aws-prod-101", null);
        List<RawCloudBillingDto> azureRecords = azure.fetchBillingAndMetrics("az-sub-202", null);

        assertTrue(awsRecords.size() >= 5, "AWS simulation should include multiple resources");
        assertTrue(azureRecords.size() >= 5, "Azure simulation should include multiple resources");

        Set<ResourceType> awsTypes = awsRecords.stream()
                .map(r -> normalizer.normalize(r).getResourceType())
                .collect(Collectors.toSet());
        Set<ResourceType> azureTypes = azureRecords.stream()
                .map(r -> normalizer.normalize(r).getResourceType())
                .collect(Collectors.toSet());

        assertTrue(awsTypes.contains(ResourceType.COMPUTE_VM));
        assertTrue(awsTypes.contains(ResourceType.STORAGE_DISK));
        assertTrue(awsTypes.contains(ResourceType.GPU_INSTANCE));
        assertTrue(azureTypes.contains(ResourceType.COMPUTE_VM));
        assertTrue(azureTypes.contains(ResourceType.STORAGE_DISK));
        assertTrue(azureTypes.contains(ResourceType.GPU_INSTANCE));

        Set<String> teams = java.util.stream.Stream.concat(awsRecords.stream(), azureRecords.stream())
                .map(r -> normalizer.normalize(r).getTeamTag())
                .collect(Collectors.toSet());
        assertTrue(teams.size() >= 4, "Simulation should span multiple teams");

        assertTrue(awsRecords.stream().allMatch(r -> r.getCostAmount() != null && r.getCostAmount() > 0));
        assertTrue(azureRecords.stream().allMatch(r -> r.getCostAmount() != null && r.getCostAmount() > 0));
    }

    @Test
    void summaryCountsCurrentUtcMonthOnlyAndKeepsLatestRecordPerResource() {
        YearMonth nowMonth = YearMonth.now(ZoneOffset.UTC);
        Instant earlierThisMonth = nowMonth.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(3600);
        Instant laterThisMonth = earlierThisMonth.plusSeconds(7200);
        Instant previousMonth = nowMonth.minusMonths(1).atDay(15).atStartOfDay().toInstant(ZoneOffset.UTC);

        NormalizedResourceRecord oldDuplicate = NormalizedResourceRecord.builder()
                .id(1L)
                .provider(CloudProvider.AWS)
                .externalResourceId("i-0a91f8c2e31b40123")
                .billingAmount(100.0)
                .collectedAt(earlierThisMonth)
                .build();
        NormalizedResourceRecord latestSameResource = NormalizedResourceRecord.builder()
                .id(2L)
                .provider(CloudProvider.AWS)
                .externalResourceId("i-0a91f8c2e31b40123")
                .billingAmount(250.0)
                .collectedAt(laterThisMonth)
                .build();
        NormalizedResourceRecord otherResourceCurrentMonth = NormalizedResourceRecord.builder()
                .id(3L)
                .provider(CloudProvider.AZURE)
                .externalResourceId("vm-azure-01")
                .billingAmount(150.0)
                .collectedAt(laterThisMonth)
                .build();
        NormalizedResourceRecord lastMonthRecord = NormalizedResourceRecord.builder()
                .id(4L)
                .provider(CloudProvider.AWS)
                .externalResourceId("i-old-month")
                .billingAmount(999.0)
                .collectedAt(previousMonth)
                .build();

        NormalizedResourceRepository resourceRepository = mock(NormalizedResourceRepository.class);
        when(resourceRepository.findAll()).thenReturn(List.of(
                oldDuplicate, latestSameResource, otherResourceCurrentMonth, lastMonthRecord
        ));
        IngestionCheckpointRepository checkpointRepository = mock(IngestionCheckpointRepository.class);
        when(checkpointRepository.count()).thenReturn(2L);

        IngestionServiceImpl service = new IngestionServiceImpl(
                List.of(),
                new CanonicalDataNormalizerImpl(),
                resourceRepository,
                checkpointRepository,
                mock(IngestionKafkaProducer.class),
                mock(IngestionRabbitProducer.class),
                mock(IngestionHistoryService.class)
        );

        IngestionSummaryResponse summary = service.getSummary();

        assertEquals(2L, summary.getTotalNormalizedRecords());
        assertEquals(400.0, summary.getTotalIngestedCostUsd());
        assertEquals(Map.of("AWS", 1L, "AZURE", 1L), summary.getRecordsByProvider());
    }

    @Test
    void globalExceptionHandlerReturnsClearErrorMessages() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<Map<String, Object>> ingRes =
                handler.handleIngestionException(new IngestionException("Fournisseur non supporté"));
        assertEquals(400, ingRes.getStatusCode().value());
        assertEquals("Fournisseur non supporté", ingRes.getBody().get("message"));

        ResponseEntity<Map<String, Object>> jsonRes =
                handler.handleUnreadableBody(new HttpMessageNotReadableException("bad json", (HttpInputMessage) null));
        assertEquals(400, jsonRes.getStatusCode().value());
        assertTrue(jsonRes.getBody().get("message").toString().contains("AWS ou AZURE"));

        ResponseEntity<Map<String, Object>> notFoundRes =
                handler.handleNotFound(new ResourceNotFoundException("Ressource introuvable (id=999)."));
        assertEquals(404, notFoundRes.getStatusCode().value());
        assertEquals("NOT_FOUND", notFoundRes.getBody().get("error"));
        assertTrue(notFoundRes.getBody().get("message").toString().contains("999"));
    }

    @Test
    void currentMonthRecordsAreDeduplicatedAndRecordByIdValidatesExistence() {
        YearMonth nowMonth = YearMonth.now(ZoneOffset.UTC);
        Instant t1 = nowMonth.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(3600);
        Instant t2 = t1.plusSeconds(3600);
        Instant prevMonth = nowMonth.minusMonths(1).atDay(10).atStartOfDay().toInstant(ZoneOffset.UTC);

        NormalizedResourceRecord oldSameRes = NormalizedResourceRecord.builder()
                .id(1L).provider(CloudProvider.AWS).externalResourceId("i-1").billingAmount(100.0).collectedAt(t1).build();
        NormalizedResourceRecord newSameRes = NormalizedResourceRecord.builder()
                .id(2L).provider(CloudProvider.AWS).externalResourceId("i-1").billingAmount(180.0).collectedAt(t2).build();
        NormalizedResourceRecord higherCostRes = NormalizedResourceRecord.builder()
                .id(3L).provider(CloudProvider.AZURE).externalResourceId("vm-2").billingAmount(450.0).collectedAt(t2).build();
        NormalizedResourceRecord lastMonthRes = NormalizedResourceRecord.builder()
                .id(4L).provider(CloudProvider.AWS).externalResourceId("i-old").billingAmount(900.0).collectedAt(prevMonth).build();

        NormalizedResourceRepository resourceRepository = mock(NormalizedResourceRepository.class);
        when(resourceRepository.findAll()).thenReturn(List.of(oldSameRes, newSameRes, higherCostRes, lastMonthRes));
        when(resourceRepository.findById(2L)).thenReturn(java.util.Optional.of(newSameRes));
        when(resourceRepository.findById(999L)).thenReturn(java.util.Optional.empty());

        IngestionServiceImpl service = new IngestionServiceImpl(
                List.of(),
                new CanonicalDataNormalizerImpl(),
                resourceRepository,
                mock(IngestionCheckpointRepository.class),
                mock(IngestionKafkaProducer.class),
                mock(IngestionRabbitProducer.class),
                mock(IngestionHistoryService.class)
        );

        List<NormalizedResourceRecord> current = service.getCurrentMonthRecords();
        assertEquals(2, current.size());
        assertEquals(3L, current.get(0).getId());
        assertEquals(2L, current.get(1).getId());

        assertEquals(2L, service.getRecordById(2L).getId());
        assertThrows(ResourceNotFoundException.class, () -> service.getRecordById(999L));
        assertThrows(IngestionException.class, () -> service.getRecordById(0L));
    }

    @Test
    void networkMetricIsSimulatedWithStableProfilesNormalizedUpdatedAndPublished() {
        AwsBillingConnectorImpl aws = new AwsBillingConnectorImpl();
        AzureBillingConnectorImpl azure = new AzureBillingConnectorImpl();
        CanonicalDataNormalizerImpl normalizer = new CanonicalDataNormalizerImpl();

        List<RawCloudBillingDto> all = new java.util.ArrayList<>();
        all.addAll(aws.fetchBillingAndMetrics("aws-prod-101", null));
        all.addAll(azure.fetchBillingAndMetrics("az-sub-202", null));

        Set<String> inactiveIds = Set.of("vol-08812bc91a7745001", "vm-legacy-01", "disk-archive-04", "pip-orphan-07");
        for (RawCloudBillingDto raw : all) {
            assertNotNull(raw.getNetworkMbps(), "networkMbps must be set for " + raw.getExternalResourceId());
            boolean isInactive = inactiveIds.stream().anyMatch(id -> raw.getExternalResourceId().contains(id));
            if (isInactive) {
                assertEquals(0.0, raw.getNetworkMbps(), "Inactive resource must keep 0.0 networkMbps: " + raw.getExternalResourceId());
            } else {
                assertTrue(raw.getNetworkMbps() > 0.0, "Active resource must have positive networkMbps: " + raw.getExternalResourceId());
            }
            NormalizedResourceRecord normalized = normalizer.normalize(raw);
            assertEquals(raw.getNetworkMbps(), normalized.getNetworkMbps());
        }

        // Verify persistence update and Kafka event carry networkMbps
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

        IngestionKafkaProducer kafkaProducer = mock(IngestionKafkaProducer.class);
        IngestionServiceImpl service = new IngestionServiceImpl(
                List.of(),
                normalizer,
                resourceRepository,
                mock(IngestionCheckpointRepository.class),
                kafkaProducer,
                mock(IngestionRabbitProducer.class),
                mock(IngestionHistoryService.class)
        );

        RawCloudBillingDto first = RawCloudBillingDto.builder()
                .externalResourceId("i-net-01")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.large")
                .region("eu-west-3")
                .costAmount(100.0)
                .networkMbps(120.5)
                .build();
        RawCloudBillingDto second = RawCloudBillingDto.builder()
                .externalResourceId("i-net-01")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.large")
                .region("eu-west-3")
                .costAmount(130.0)
                .networkMbps(245.8)
                .build();

        service.ingestSinglePayload(first);
        NormalizedResourceRecord updated = service.ingestSinglePayload(second);
        assertEquals(245.8, updated.getNetworkMbps());

        org.mockito.ArgumentCaptor<NormalizedCostEvent> createdCaptor = org.mockito.ArgumentCaptor.forClass(NormalizedCostEvent.class);
        verify(kafkaProducer).publishNormalizedCostEvent(createdCaptor.capture());
        assertEquals(120.5, createdCaptor.getValue().getNetworkMbps());

        org.mockito.ArgumentCaptor<NormalizedCostEvent> updatedCaptor = org.mockito.ArgumentCaptor.forClass(NormalizedCostEvent.class);
        verify(kafkaProducer).publishUpdatedCostEvent(updatedCaptor.capture());
        assertEquals(245.8, updatedCaptor.getValue().getNetworkMbps());
    }
}
