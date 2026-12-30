package com.cloudoptima.cost.service;

import com.cloudoptima.cost.api.ApiDtos.BudgetThresholdAlertEvent;
import com.cloudoptima.cost.api.ApiDtos.CostAllocationLineResponse;
import com.cloudoptima.cost.api.ApiDtos.IngestCostRecordRequest;
import com.cloudoptima.cost.api.ApiDtos.IngestCostResultResponse;
import com.cloudoptima.cost.api.ApiDtos.ReallocateResponse;
import com.cloudoptima.cost.domain.AllocationRuleEntity;
import com.cloudoptima.cost.domain.AllocationSource;
import com.cloudoptima.cost.domain.AllocationStrategy;
import com.cloudoptima.cost.domain.CloudCostRecordEntity;
import com.cloudoptima.cost.domain.CostAllocationEntity;
import com.cloudoptima.cost.domain.CostCenterEntity;
import com.cloudoptima.cost.events.AllocationEventPublisher;
import com.cloudoptima.cost.model.SplitShare;
import com.cloudoptima.cost.model.TagResolution;
import com.cloudoptima.cost.repository.AllocationRuleRepository;
import com.cloudoptima.cost.repository.CloudCostRecordRepository;
import com.cloudoptima.cost.repository.CostAllocationEntityRepository;
import com.cloudoptima.cost.repository.CostCenterRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Core imputation engine attributing cloud costs to teams, products, environments,
 * and cost centers via smart tagging, priority rules, and shared-cost splitting.
 */
@Service
public class CostAllocationEngineService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.0000");
    private static final String UNALLOCATED = "unallocated";
    private static final String DEFAULT_ENV = "unknown";

    private final CloudCostRecordRepository costRecordRepository;
    private final CostAllocationEntityRepository allocationRepository;
    private final AllocationRuleRepository ruleRepository;
    private final CostCenterRepository costCenterRepository;
    private final SmartTaggingService smartTaggingService;
    private final JsonHelper jsonHelper;
    private final AllocationEventPublisher eventPublisher;
    private final BigDecimal budgetAlertThresholdPercent;

    public CostAllocationEngineService(
            CloudCostRecordRepository costRecordRepository,
            CostAllocationEntityRepository allocationRepository,
            AllocationRuleRepository ruleRepository,
            CostCenterRepository costCenterRepository,
            SmartTaggingService smartTaggingService,
            JsonHelper jsonHelper,
            AllocationEventPublisher eventPublisher,
            @Value("${cloudoptima.cost.budget-alert-threshold-percent:80.0}") BigDecimal budgetAlertThresholdPercent
    ) {
        this.costRecordRepository = costRecordRepository;
        this.allocationRepository = allocationRepository;
        this.ruleRepository = ruleRepository;
        this.costCenterRepository = costCenterRepository;
        this.smartTaggingService = smartTaggingService;
        this.jsonHelper = jsonHelper;
        this.eventPublisher = eventPublisher;
        this.budgetAlertThresholdPercent = budgetAlertThresholdPercent;
    }

    /**
     * Ingests a batch of normalized cost records idempotently and produces cost allocations.
     */
    @Transactional
    public IngestCostResultResponse ingestAndAllocate(List<IngestCostRecordRequest> requests) {
        List<AllocationRuleEntity> activeRules = ruleRepository.findByActiveTrueOrderByPriorityAscIdAsc();
        List<CostAllocationLineResponse> generatedLines = new ArrayList<>();
        int newlyCreated = 0;
        int skippedDuplicates = 0;

        for (IngestCostRecordRequest request : requests) {
            validatePeriod(request);
            String idempotencyKey = resolveIdempotencyKey(request);

            if (costRecordRepository.findByIdempotencyKey(idempotencyKey).isPresent()) {
                skippedDuplicates++;
                continue;
            }

            TagResolution tagResolution = smartTaggingService.resolveTags(
                    request.externalResourceId(),
                    request.tags()
            );

            CloudCostRecordEntity record = buildRecordEntity(request, idempotencyKey, tagResolution);
            CloudCostRecordEntity savedRecord = costRecordRepository.saveAndFlush(record);
            newlyCreated++;

            List<CostAllocationEntity> allocations = computeAllocations(savedRecord, tagResolution, activeRules);
            List<CostAllocationEntity> savedAllocations = allocationRepository.saveAll(allocations);
            for (CostAllocationEntity allocation : savedAllocations) {
                generatedLines.add(toLineResponse(allocation, savedRecord));
            }
        }

        publishReportingFeeds(generatedLines);

        return new IngestCostResultResponse(
                requests.size(),
                newlyCreated,
                skippedDuplicates,
                generatedLines.size(),
                generatedLines
        );
    }

    /**
     * Re-evaluates existing cost records using the latest active allocation rules.
     */
    @Transactional
    public ReallocateResponse reallocate(boolean onlyUnallocated) {
        List<AllocationRuleEntity> activeRules = ruleRepository.findByActiveTrueOrderByPriorityAscIdAsc();
        List<CloudCostRecordEntity> targetRecords;

        if (onlyUnallocated) {
            List<Long> unallocatedIds = allocationRepository.findCostRecordIdsByAllocationSource(
                    AllocationSource.UNALLOCATED
            );
            targetRecords = unallocatedIds.isEmpty()
                    ? List.of()
                    : costRecordRepository.findAllById(unallocatedIds);
        } else {
            targetRecords = costRecordRepository.findAll();
        }

        List<CostAllocationLineResponse> generatedLines = new ArrayList<>();
        for (CloudCostRecordEntity record : targetRecords) {
            Map<String, String> rawTags = jsonHelper.readTagsMap(record.getRawTagsJson());
            TagResolution tagResolution = smartTaggingService.resolveTags(record.getExternalResourceId(), rawTags);
            record.setResolvedTeam(tagResolution.team());
            record.setResolvedProduct(tagResolution.product());
            record.setResolvedEnvironment(tagResolution.environment());
            record.setComplianceStatus(tagResolution.complianceStatus());
            costRecordRepository.save(record);

            allocationRepository.deleteByCostRecordId(record.getId());
            allocationRepository.flush();

            List<CostAllocationEntity> recomputed = computeAllocations(record, tagResolution, activeRules);
            List<CostAllocationEntity> saved = allocationRepository.saveAll(recomputed);
            for (CostAllocationEntity allocation : saved) {
                generatedLines.add(toLineResponse(allocation, record));
            }
        }

        publishReportingFeeds(generatedLines);

        return new ReallocateResponse(targetRecords.size(), generatedLines.size());
    }

    private void publishReportingFeeds(List<CostAllocationLineResponse> generatedLines) {
        if (generatedLines.isEmpty()) {
            return;
        }
        eventPublisher.publishAllocations(generatedLines);

        Set<String> touchedCostCenters = new LinkedHashSet<>();
        for (CostAllocationLineResponse line : generatedLines) {
            touchedCostCenters.add(line.costCenterCode());
        }

        List<BudgetThresholdAlertEvent> alerts = new ArrayList<>();
        for (String code : touchedCostCenters) {
            CostCenterEntity center = costCenterRepository.findByCodeIgnoreCase(code).orElse(null);
            if (center == null || center.getMonthlyBudget().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal currentSpend = allocationRepository.sumAllocatedAmountByCostCenterCode(center.getCode());
            BigDecimal utilization = currentSpend
                    .multiply(new BigDecimal("100"))
                    .divide(center.getMonthlyBudget(), 2, RoundingMode.HALF_UP);
            if (utilization.compareTo(budgetAlertThresholdPercent) >= 0) {
                alerts.add(new BudgetThresholdAlertEvent(
                        center.getCode(),
                        center.getName(),
                        currentSpend.setScale(4, RoundingMode.HALF_UP),
                        center.getMonthlyBudget(),
                        utilization,
                        budgetAlertThresholdPercent,
                        center.getCurrency(),
                        Instant.now()
                ));
            }
        }
        if (!alerts.isEmpty()) {
            eventPublisher.publishBudgetAlerts(alerts);
        }
    }

    private List<CostAllocationEntity> computeAllocations(
            CloudCostRecordEntity record,
            TagResolution tagResolution,
            List<AllocationRuleEntity> activeRules
    ) {
        AllocationRuleEntity matchedRule = findFirstMatchingRule(record, tagResolution.normalizedTags(), activeRules);

        if (matchedRule != null && matchedRule.getStrategy() == AllocationStrategy.SHARED_SPLIT) {
            return buildSharedSplitAllocations(record, tagResolution, matchedRule);
        }

        if (matchedRule != null) {
            String team = firstNonBlank(matchedRule.getTargetTeam(), tagResolution.team(), UNALLOCATED);
            String product = firstNonBlank(matchedRule.getTargetProduct(), tagResolution.product(), UNALLOCATED);
            String env = firstNonBlank(matchedRule.getTargetEnvironment(), tagResolution.environment(), DEFAULT_ENV);
            String costCenter = firstNonBlank(
                    matchedRule.getCostCenterCode(),
                    tagResolution.costCenterCode(),
                    deriveCostCenterCode(team)
            );
            return List.of(createAllocationEntity(
                    record,
                    team,
                    product,
                    env,
                    costCenter,
                    ONE_HUNDRED,
                    record.getAmount().setScale(4, RoundingMode.HALF_UP),
                    AllocationSource.RULE_INFERRED,
                    matchedRule.getName()
            ));
        }

        if (tagResolution.team() != null) {
            String product = firstNonBlank(tagResolution.product(), UNALLOCATED);
            String env = firstNonBlank(tagResolution.environment(), DEFAULT_ENV);
            String costCenter = firstNonBlank(tagResolution.costCenterCode(), deriveCostCenterCode(tagResolution.team()));
            AllocationSource source = tagResolution.inferredFromNaming()
                    ? AllocationSource.RULE_INFERRED
                    : AllocationSource.DIRECT_TAG;

            return List.of(createAllocationEntity(
                    record,
                    tagResolution.team(),
                    product,
                    env,
                    costCenter,
                    ONE_HUNDRED,
                    record.getAmount().setScale(4, RoundingMode.HALF_UP),
                    source,
                    null
            ));
        }

        return List.of(createAllocationEntity(
                record,
                UNALLOCATED,
                firstNonBlank(tagResolution.product(), UNALLOCATED),
                firstNonBlank(tagResolution.environment(), DEFAULT_ENV),
                UNALLOCATED.toUpperCase(Locale.ROOT),
                ONE_HUNDRED,
                record.getAmount().setScale(4, RoundingMode.HALF_UP),
                AllocationSource.UNALLOCATED,
                null
        ));
    }

    private List<CostAllocationEntity> buildSharedSplitAllocations(
            CloudCostRecordEntity record,
            TagResolution tagResolution,
            AllocationRuleEntity rule
    ) {
        List<SplitShare> shares = jsonHelper.readSplitShares(rule.getSplitAllocationsJson());
        BigDecimal totalAmount = record.getAmount().setScale(4, RoundingMode.HALF_UP);
        BigDecimal remaining = totalAmount;
        List<CostAllocationEntity> result = new ArrayList<>(shares.size());

        for (int i = 0; i < shares.size(); i++) {
            SplitShare share = shares.get(i);
            BigDecimal allocated;
            if (i == shares.size() - 1) {
                allocated = remaining;
            } else {
                allocated = totalAmount.multiply(share.percentage())
                        .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
                remaining = remaining.subtract(allocated);
            }

            result.add(createAllocationEntity(
                    record,
                    share.team().trim().toLowerCase(Locale.ROOT),
                    firstNonBlank(share.product(), tagResolution.product(), "shared-infra"),
                    firstNonBlank(share.environment(), tagResolution.environment(), DEFAULT_ENV),
                    share.costCenterCode().trim().toUpperCase(Locale.ROOT),
                    share.percentage().setScale(4, RoundingMode.HALF_UP),
                    allocated,
                    AllocationSource.SHARED_SPLIT,
                    rule.getName()
            ));
        }
        return result;
    }

    private AllocationRuleEntity findFirstMatchingRule(
            CloudCostRecordEntity record,
            Map<String, String> normalizedTags,
            List<AllocationRuleEntity> rules
    ) {
        for (AllocationRuleEntity rule : rules) {
            if (matchesRule(record, normalizedTags, rule)) {
                return rule;
            }
        }
        return null;
    }

    private boolean matchesRule(
            CloudCostRecordEntity record,
            Map<String, String> normalizedTags,
            AllocationRuleEntity rule
    ) {
        if (rule.getMatchProvider() != null && rule.getMatchProvider() != record.getProvider()) {
            return false;
        }
        if (rule.getMatchResourceType() != null
                && !rule.getMatchResourceType().equalsIgnoreCase(record.getResourceType())) {
            return false;
        }
        if (rule.getMatchResourcePrefix() != null
                && !record.getExternalResourceId().toLowerCase(Locale.ROOT)
                .startsWith(rule.getMatchResourcePrefix().toLowerCase(Locale.ROOT))) {
            return false;
        }
        if (rule.getMatchTagKey() != null) {
            String tagVal = normalizedTags.get(rule.getMatchTagKey().toLowerCase(Locale.ROOT));
            if (tagVal == null) {
                return false;
            }
            if (rule.getMatchTagValue() != null && !rule.getMatchTagValue().equalsIgnoreCase(tagVal)) {
                return false;
            }
        }
        return true;
    }

    private CloudCostRecordEntity buildRecordEntity(
            IngestCostRecordRequest request,
            String idempotencyKey,
            TagResolution tagResolution
    ) {
        CloudCostRecordEntity entity = new CloudCostRecordEntity();
        entity.setIdempotencyKey(idempotencyKey);
        entity.setExternalResourceId(request.externalResourceId().trim());
        entity.setProvider(request.provider());
        entity.setResourceType(request.resourceType().trim());
        entity.setRegion(request.region().trim());
        entity.setOwner(request.owner() != null ? request.owner().trim() : null);
        entity.setPeriodStart(request.periodStart());
        entity.setPeriodEnd(request.periodEnd());
        entity.setAmount(request.amount().setScale(4, RoundingMode.HALF_UP));
        entity.setCurrency(request.currency() != null && !request.currency().isBlank()
                ? request.currency().trim().toUpperCase(Locale.ROOT)
                : "USD");
        entity.setBillingCategory(request.billingCategory().trim());
        entity.setUsageUnit(request.usageUnit());
        entity.setUsageQuantity(request.usageQuantity());
        entity.setRawTagsJson(jsonHelper.writeJson(tagResolution.normalizedTags()));
        entity.setResolvedTeam(tagResolution.team());
        entity.setResolvedProduct(tagResolution.product());
        entity.setResolvedEnvironment(tagResolution.environment());
        entity.setComplianceStatus(tagResolution.complianceStatus());
        return entity;
    }

    private CostAllocationEntity createAllocationEntity(
            CloudCostRecordEntity record,
            String team,
            String product,
            String environment,
            String costCenterCode,
            BigDecimal percentage,
            BigDecimal allocatedAmount,
            AllocationSource source,
            String ruleName
    ) {
        CostAllocationEntity allocation = new CostAllocationEntity();
        allocation.setCostRecord(record);
        allocation.setTeam(team);
        allocation.setProduct(product);
        allocation.setEnvironment(environment);
        allocation.setCostCenterCode(costCenterCode);
        allocation.setAllocationPercentage(percentage);
        allocation.setAllocatedAmount(allocatedAmount);
        allocation.setAllocationSource(source);
        allocation.setRuleName(ruleName);
        return allocation;
    }

    public CostAllocationLineResponse toLineResponse(CostAllocationEntity allocation, CloudCostRecordEntity record) {
        return new CostAllocationLineResponse(
                allocation.getId(),
                record.getId(),
                record.getExternalResourceId(),
                record.getProvider(),
                record.getResourceType(),
                record.getRegion(),
                record.getPeriodStart(),
                record.getPeriodEnd(),
                record.getAmount(),
                record.getCurrency(),
                allocation.getTeam(),
                allocation.getProduct(),
                allocation.getEnvironment(),
                allocation.getCostCenterCode(),
                allocation.getAllocationPercentage(),
                allocation.getAllocatedAmount(),
                allocation.getAllocationSource(),
                allocation.getRuleName(),
                record.getComplianceStatus()
        );
    }

    private void validatePeriod(IngestCostRecordRequest request) {
        if (request.periodEnd().isBefore(request.periodStart())) {
            throw new IllegalArgumentException(
                    "periodEnd must not be before periodStart for resource: " + request.externalResourceId()
            );
        }
    }

    private String resolveIdempotencyKey(IngestCostRecordRequest request) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            return request.idempotencyKey().trim();
        }
        String raw = String.join("|",
                request.provider().name(),
                request.externalResourceId().trim(),
                request.periodStart().toString(),
                request.periodEnd().toString(),
                request.billingCategory().trim()
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String deriveCostCenterCode(String team) {
        return "CC-" + team.trim().toUpperCase(Locale.ROOT);
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }
}
