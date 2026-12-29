package com.cloudoptima.ingestion.service.impl;

import com.cloudoptima.ingestion.connector.CloudProviderConnector;
import com.cloudoptima.ingestion.dto.*;
import com.cloudoptima.ingestion.exception.IngestionException;
import com.cloudoptima.ingestion.exception.ResourceNotFoundException;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.IngestionCheckpoint;
import com.cloudoptima.ingestion.model.IngestionCollectionHistory;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.normalizer.CanonicalDataNormalizer;
import com.cloudoptima.ingestion.repository.IngestionCheckpointRepository;
import com.cloudoptima.ingestion.repository.NormalizedResourceRepository;
import com.cloudoptima.ingestion.service.IngestionHistoryService;
import com.cloudoptima.ingestion.service.IngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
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
    private final IngestionHistoryService historyService;

    @Override
    @Transactional
    public List<NormalizedResourceRecord> triggerCollection(CollectionTriggerRequest request) {
        String providerName = (request != null && request.getProvider() != null)
                ? request.getProvider().name()
                : "UNKNOWN";
        String accountId = (request != null && request.getAccountId() != null)
                ? request.getAccountId().trim()
                : "";

        try {
            if (accountId.isEmpty()) {
                throw new IngestionException("Le numéro de compte est obligatoire.");
            }

            if (request.isAsyncViaRabbitMq()) {
                IngestionJobCommand command = IngestionJobCommand.builder()
                        .jobId(UUID.randomUUID().toString())
                        .provider(request.getProvider())
                        .accountId(accountId)
                        .requestedBy("api-trigger")
                        .build();
                rabbitProducer.enqueueCollectionJob(command);
                return List.of();
            }

            CloudProviderConnector connector = connectors.stream()
                    .filter(c -> c.getSupportedProvider() == request.getProvider())
                    .findFirst()
                    .orElseThrow(() -> new IngestionException("Fournisseur cloud non supporté : " + request.getProvider()));

            IngestionCheckpoint checkpoint = checkpointRepository.findByAccountId(accountId)
                    .orElseGet(() -> IngestionCheckpoint.builder()
                            .provider(request.getProvider())
                            .accountId(accountId)
                            .totalRecordsIngested(0L)
                            .status("INITIALIZED")
                            .build());

            if (checkpoint.getId() != null && checkpoint.getProvider() != request.getProvider()) {
                throw new IngestionException("Le compte '" + accountId + "' est déjà enregistré pour le fournisseur "
                        + checkpoint.getProvider() + ".");
            }

            List<RawCloudBillingDto> rawRecords = connector.fetchBillingAndMetrics(
                    accountId,
                    checkpoint.getLastCheckpointToken()
            );

            List<NormalizedResourceRecord> savedRecords = new ArrayList<>();
            String latestToken = checkpoint.getLastCheckpointToken();
            long newlyCreatedCount = 0L;

            for (RawCloudBillingDto raw : rawRecords) {
                boolean existedBefore = hasExistingMonthlyRecord(raw);
                NormalizedResourceRecord normalized = ingestSinglePayload(raw);
                savedRecords.add(normalized);
                if (!existedBefore) {
                    newlyCreatedCount++;
                }
                if (raw.getCheckpointToken() != null) {
                    latestToken = raw.getCheckpointToken();
                }
            }

            checkpoint.setLastCheckpointToken(latestToken);
            checkpoint.setTotalRecordsIngested((checkpoint.getTotalRecordsIngested() != null ? checkpoint.getTotalRecordsIngested() : 0L) + newlyCreatedCount);
            checkpoint.setLastSuccessAt(Instant.now());
            checkpoint.setStatus("COMPLETED");
            checkpointRepository.save(checkpoint);

            historyService.recordAndPublish(providerName, accountId, savedRecords.size(), "SUCCESS", null);

            return savedRecords;
        } catch (RuntimeException ex) {
            historyService.recordAndPublish(providerName, accountId, 0, "FAILED", ex.getMessage());
            throw ex;
        }
    }

    private boolean hasExistingMonthlyRecord(RawCloudBillingDto rawDto) {
        NormalizedResourceRecord candidate = normalizer.normalize(rawDto);
        return resourceRepository.existsByIdempotencyKey(candidate.getIdempotencyKey());
    }

    @Override
    @Transactional
    public NormalizedResourceRecord ingestSinglePayload(RawCloudBillingDto rawDto) {
        NormalizedResourceRecord normalized = normalizer.normalize(rawDto);
        Optional<NormalizedResourceRecord> existingOpt =
                resourceRepository.findByIdempotencyKey(normalized.getIdempotencyKey());
        if (existingOpt.isPresent()) {
            NormalizedResourceRecord existing = existingOpt.get();
            Double previousCost = existing.getBillingAmount();
            Double newCost = normalized.getBillingAmount();
            boolean costChanged = hasCostChanged(previousCost, newCost);

            existing.setBillingAmount(newCost);
            existing.setCurrency(normalized.getCurrency());
            existing.setUsageQuantity(normalized.getUsageQuantity());
            existing.setUsageUnit(normalized.getUsageUnit());
            existing.setCpuUtilization(normalized.getCpuUtilization());
            existing.setMemoryUtilization(normalized.getMemoryUtilization());
            existing.setStorageGb(normalized.getStorageGb());
            existing.setNetworkMbps(normalized.getNetworkMbps());
            existing.setAttached(normalized.getAttached());
            existing.setResourceState(normalized.getResourceState());
            existing.setCheckpointToken(normalized.getCheckpointToken());
            existing.setCollectedAt(normalized.getCollectedAt());
            NormalizedResourceRecord updated = resourceRepository.save(existing);

            if (costChanged) {
                log.debug("Cost changed for idempotency key [{}] ({} -> {}); publishing to billing.updated",
                        updated.getIdempotencyKey(), previousCost, newCost);
                kafkaProducer.publishUpdatedCostEvent(toKafkaEvent(updated));
            } else {
                log.debug("Updated existing ingestion record via idempotency key [{}] with unchanged cost ({}); no Kafka publish",
                        updated.getIdempotencyKey(), newCost);
            }
            return updated;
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
    public List<IngestionCollectionHistory> getCollectionHistory() {
        return historyService.getAllHistory();
    }

    @Override
    public List<NormalizedResourceRecord> getCurrentMonthRecords() {
        YearMonth currentMonth = YearMonth.now(ZoneOffset.UTC);
        Map<String, NormalizedResourceRecord> latestByResource = new LinkedHashMap<>();

        for (NormalizedResourceRecord record : resourceRepository.findAll()) {
            if (record.getCollectedAt() == null || record.getProvider() == null || record.getExternalResourceId() == null) {
                continue;
            }
            YearMonth recordMonth = YearMonth.from(record.getCollectedAt().atOffset(ZoneOffset.UTC));
            if (!recordMonth.equals(currentMonth)) {
                continue;
            }
            String resourceKey = record.getProvider().name() + "|" + record.getExternalResourceId();
            NormalizedResourceRecord existing = latestByResource.get(resourceKey);
            if (existing == null || isNewer(record, existing)) {
                latestByResource.put(resourceKey, record);
            }
        }

        List<NormalizedResourceRecord> result = new ArrayList<>(latestByResource.values());
        result.sort(Comparator.comparing(
                r -> r.getBillingAmount() != null ? r.getBillingAmount() : 0.0,
                Comparator.reverseOrder()
        ));
        return result;
    }

    @Override
    public NormalizedResourceRecord getRecordById(Long id) {
        if (id == null || id <= 0) {
            throw new IngestionException("Identifiant de ressource invalide.");
        }
        return resourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ressource introuvable (id=" + id + ")."));
    }

    @Override
    public IngestionSummaryResponse getSummary() {
        YearMonth currentMonth = YearMonth.now(ZoneOffset.UTC);
        List<NormalizedResourceRecord> currentResources = getCurrentMonthRecords();
        double totalCost = currentResources.stream()
                .mapToDouble(r -> r.getBillingAmount() != null ? r.getBillingAmount() : 0.0)
                .sum();
        Map<String, Long> byProvider = currentResources.stream()
                .collect(Collectors.groupingBy(r -> r.getProvider().name(), Collectors.counting()));

        return IngestionSummaryResponse.builder()
                .totalNormalizedRecords(currentResources.size())
                .activeCheckpoints(checkpointRepository.count())
                .totalIngestedCostUsd(Math.round(totalCost * 100.0) / 100.0)
                .recordsByProvider(byProvider)
                .message("Ingestion service operational (EF-ING) - " + currentMonth)
                .build();
    }

    private boolean hasCostChanged(Double previousCost, Double newCost) {
        if (previousCost == null && newCost == null) {
            return false;
        }
        if (previousCost == null || newCost == null) {
            return true;
        }
        return Math.abs(previousCost - newCost) > 1e-6;
    }

    private boolean isNewer(NormalizedResourceRecord candidate, NormalizedResourceRecord existing) {
        int cmp = candidate.getCollectedAt().compareTo(existing.getCollectedAt());
        if (cmp != 0) {
            return cmp > 0;
        }
        long candidateId = candidate.getId() != null ? candidate.getId() : 0L;
        long existingId = existing.getId() != null ? existing.getId() : 0L;
        return candidateId >= existingId;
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
                .networkMbps(record.getNetworkMbps())
                .attached(record.getAttached())
                .idempotencyKey(record.getIdempotencyKey())
                .collectedAt(record.getCollectedAt())
                .build();
    }
}
