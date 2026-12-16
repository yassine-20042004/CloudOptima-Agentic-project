package com.cloudoptima.ingestion.service.impl;

import com.cloudoptima.ingestion.connector.CloudProviderConnector;
import com.cloudoptima.ingestion.dto.*;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.normalizer.CanonicalDataNormalizer;
import com.cloudoptima.ingestion.repository.IngestionCheckpointRepository;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.IngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionServiceImpl implements IngestionService {

    private final List<CloudProviderConnector> connectors;
    private final CanonicalDataNormalizer normalizer;
    private final NormalizedResourceRepository resourceRepository;
    private final IngestionCheckpointRepository checkpointRepository;
    private final IngestionKafkaProducer kafkaProducer;
    private final IngestionRabbitProducer rabbitProducer;

    @Override
    @Transactional
    public List<NormalizedResourceRecord> triggerCollection(CollectionTriggerRequest request) {
        if (request.isAsyncViaRabbitMq()) {
            IngestionJobCommand command = IngestionJobCommand.builder()
                    .jobId(UUID.randomUUID().toString())
                    .provider(request.getProvider())
                    .accountId(request.getAccountId())
                    .requestedBy("api-trigger")
                    .build();
            rabbitProducer.enqueueCollectionJob(command);
            return List.of();
        }

        CloudProviderConnector connector = connectors.stream()
                .filter(c -> c.getSupportedProvider() == request.getProvider())
                .findFirst()
                .orElseThrow(() -> new IngestionException("Unsupported cloud provider: " + request.getProvider()));

        IngestionCheckpoint checkpoint = checkpointRepository.findByAccountId(request.getAccountId())
                .orElseGet(() -> IngestionCheckpoint.builder()
                        .provider(request.getProvider())
                        .accountId(request.getAccountId())
                        .totalRecordsIngested(0L)
                        .status("INITIALIZED")
                        .build());

        List<RawCloudBillingDto> rawRecords = connector.fetchBillingAndMetrics(
                request.getAccountId(),
                checkpoint.getLastCheckpointToken()
        );

        List<NormalizedResourceRecord> savedRecords = new ArrayList<>();
        String latestToken = checkpoint.getLastCheckpointToken();

        for (RawCloudBillingDto raw : rawRecords) {
            NormalizedResourceRecord normalized = ingestSinglePayload(raw);
            savedRecords.add(normalized);
            if (raw.getCheckpointToken() != null) {
                latestToken = raw.getCheckpointToken();
            }
        }

        checkpoint.setLastCheckpointToken(latestToken);
        checkpoint.setTotalRecordsIngested((checkpoint.getTotalRecordsIngested() != null ? checkpoint.getTotalRecordsIngested() : 0L) + savedRecords.size());
        checkpoint.setLastSuccessAt(Instant.now());
        checkpoint.setStatus("COMPLETED");
        checkpointRepository.save(checkpoint);

        return savedRecords;
    }

    @Override
    @Transactional
    public NormalizedResourceRecord ingestSinglePayload(RawCloudBillingDto rawDto) {
        NormalizedResourceRecord normalized = normalizer.normalize(rawDto);
        if (resourceRepository.existsByIdempotencyKey(normalized.getIdempotencyKey())) {
            log.debug("Duplicate ingestion skipped via idempotency key [{}]", normalized.getIdempotencyKey());
            return normalized;
        }

        NormalizedResourceRecord saved = resourceRepository.save(normalized);
        kafkaProducer.publishNormalizedCostEvent(toKafkaEvent(saved));
        return saved;
    }

    @Override
    public List<NormalizedResourceRecord> getAllNormalizedRecords() {
        return resourceRepository.findAll();
    }

    @Override
    public List<IngestionCheckpoint> getAllCheckpoints() {
        return checkpointRepository.findAll();
    }

    @Override
    public IngestionSummaryResponse getSummary() {
        List<NormalizedResourceRecord> all = resourceRepository.findAll();
        double totalCost = all.stream().mapToDouble(NormalizedResourceRecord::getBillingAmount).sum();
        Map<String, Long> byProvider = all.stream()
                .collect(Collectors.groupingBy(r -> r.getProvider().name(), Collectors.counting()));

        return IngestionSummaryResponse.builder()
                .totalNormalizedRecords(all.size())
                .activeCheckpoints(checkpointRepository.count())
                .totalIngestedCostUsd(Math.round(totalCost * 100.0) / 100.0)
                .recordsByProvider(byProvider)
                .message("Ingestion service operational (EF-ING)")
                .build();
    }

    private NormalizedCostEvent toKafkaEvent(NormalizedResourceRecord record) {
        return NormalizedCostEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .externalResourceId(record.getExternalResourceId())
                .provider(record.getProvider().name())
                .resourceType(record.getResourceType().name())
                .region(record.getRegion())
                .owner(record.getOwner())
                .teamTag(record.getTeamTag())
                .productTag(record.getProductTag())
                .environmentTag(record.getEnvironmentTag())
                .resourceState(record.getResourceState())
                .billingAmount(record.getBillingAmount())
                .currency(record.getCurrency())
                .usageQuantity(record.getUsageQuantity())
                .usageUnit(record.getUsageUnit())
                .cpuUtilization(record.getCpuUtilization())
                .memoryUtilization(record.getMemoryUtilization())
                .storageGb(record.getStorageGb())
                .attached(record.getAttached())
                .idempotencyKey(record.getIdempotencyKey())
                .collectedAt(record.getCollectedAt())
                .build();
    }
}
