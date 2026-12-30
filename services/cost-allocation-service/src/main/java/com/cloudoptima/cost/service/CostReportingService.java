package com.cloudoptima.cost.service;

import com.cloudoptima.cost.api.ApiDtos.CostAllocationLineResponse;
import com.cloudoptima.cost.api.ApiDtos.CostReportFeedResponse;
import com.cloudoptima.cost.api.ApiDtos.CostSummaryBucket;
import com.cloudoptima.cost.api.ApiDtos.CostSummaryResponse;
import com.cloudoptima.cost.api.ApiDtos.NonCompliantResourceItem;
import com.cloudoptima.cost.api.ApiDtos.SpendTrendPoint;
import com.cloudoptima.cost.api.ApiDtos.SpendTrendResponse;
import com.cloudoptima.cost.api.ApiDtos.TagComplianceResponse;
import com.cloudoptima.cost.domain.CloudCostRecordEntity;
import com.cloudoptima.cost.domain.CloudProviderType;
import com.cloudoptima.cost.domain.CostAllocationEntity;
import com.cloudoptima.cost.domain.CostCenterEntity;
import com.cloudoptima.cost.domain.GroupByDimension;
import com.cloudoptima.cost.domain.TagComplianceStatus;
import com.cloudoptima.cost.domain.TrendGranularity;
import com.cloudoptima.cost.model.TagResolution;
import com.cloudoptima.cost.repository.CloudCostRecordRepository;
import com.cloudoptima.cost.repository.CostAllocationEntityRepository;
import com.cloudoptima.cost.repository.CostCenterRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Provides showback queries, dimensional spend summaries, budget utilization, and tag compliance reports.
 */
@Service
public class CostReportingService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final CostAllocationEntityRepository allocationRepository;
    private final CloudCostRecordRepository costRecordRepository;
    private final CostCenterRepository costCenterRepository;
    private final CostAllocationEngineService engineService;
    private final SmartTaggingService smartTaggingService;
    private final JsonHelper jsonHelper;

    public CostReportingService(
            CostAllocationEntityRepository allocationRepository,
            CloudCostRecordRepository costRecordRepository,
            CostCenterRepository costCenterRepository,
            CostAllocationEngineService engineService,
            SmartTaggingService smartTaggingService,
            JsonHelper jsonHelper
    ) {
        this.allocationRepository = allocationRepository;
        this.costRecordRepository = costRecordRepository;
        this.costCenterRepository = costCenterRepository;
        this.engineService = engineService;
        this.smartTaggingService = smartTaggingService;
        this.jsonHelper = jsonHelper;
    }

    @Transactional(readOnly = true)
    public List<CostAllocationLineResponse> queryAllocations(
            String team,
            String product,
            String environment,
            String costCenterCode,
            CloudProviderType provider,
            Instant periodStart,
            Instant periodEnd
    ) {
        return allocationRepository.findFiltered(
                        blankToNull(team),
                        blankToNull(product),
                        blankToNull(environment),
                        blankToNull(costCenterCode),
                        provider,
                        periodStart,
                        periodEnd
                ).stream()
                .map(a -> engineService.toLineResponse(a, a.getCostRecord()))
                .toList();
    }

    @Transactional(readOnly = true)
    public CostSummaryResponse getSummary(
            GroupByDimension groupBy,
            Instant periodStart,
            Instant periodEnd
    ) {
        List<CostAllocationEntity> allocations = allocationRepository.findFiltered(
                null, null, null, null, null, periodStart, periodEnd
        );

        Map<String, CostCenterEntity> centersByCode = new LinkedHashMap<>();
        if (groupBy == GroupByDimension.COST_CENTER) {
            for (CostCenterEntity cc : costCenterRepository.findAll()) {
                centersByCode.put(cc.getCode().toUpperCase(Locale.ROOT), cc);
            }
        }

        Map<String, BucketAccumulator> grouped = new LinkedHashMap<>();
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (CostAllocationEntity allocation : allocations) {
            String key = extractDimensionKey(allocation, groupBy);
            grouped.computeIfAbsent(key, ignored -> new BucketAccumulator())
                    .add(allocation.getAllocatedAmount());
            grandTotal = grandTotal.add(allocation.getAllocatedAmount());
        }

        final BigDecimal finalTotal = grandTotal.setScale(4, RoundingMode.HALF_UP);
        List<CostSummaryBucket> buckets = new ArrayList<>(grouped.size());
        for (Map.Entry<String, BucketAccumulator> entry : grouped.entrySet()) {
            String key = entry.getKey();
            BucketAccumulator acc = entry.getValue();
            BigDecimal amount = acc.total.setScale(4, RoundingMode.HALF_UP);
            BigDecimal sharePercent = finalTotal.compareTo(BigDecimal.ZERO) > 0
                    ? amount.multiply(ONE_HUNDRED).divide(finalTotal, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            BigDecimal budget = null;
            BigDecimal budgetUtilization = null;
            if (groupBy == GroupByDimension.COST_CENTER) {
                CostCenterEntity cc = centersByCode.get(key.toUpperCase(Locale.ROOT));
                if (cc != null) {
                    budget = cc.getMonthlyBudget();
                    if (budget.compareTo(BigDecimal.ZERO) > 0) {
                        budgetUtilization = amount.multiply(ONE_HUNDRED)
                                .divide(budget, 2, RoundingMode.HALF_UP);
                    }
                }
            }

            buckets.add(new CostSummaryBucket(key, amount, sharePercent, acc.count, budget, budgetUtilization));
        }

        buckets.sort(Comparator.comparing(CostSummaryBucket::totalAllocatedAmount).reversed());

        return new CostSummaryResponse(groupBy, finalTotal, "USD", buckets);
    }

    @Transactional(readOnly = true)
    public TagComplianceResponse getComplianceReport() {
        List<CloudCostRecordEntity> allRecords = costRecordRepository.findAll();

        long compliantCount = 0;
        long partialCount = 0;
        long untaggedCount = 0;
        BigDecimal totalSpend = BigDecimal.ZERO;
        BigDecimal compliantSpend = BigDecimal.ZERO;
        List<NonCompliantResourceItem> nonCompliantItems = new ArrayList<>();

        for (CloudCostRecordEntity record : allRecords) {
            totalSpend = totalSpend.add(record.getAmount());
            if (record.getComplianceStatus() == TagComplianceStatus.COMPLIANT) {
                compliantCount++;
                compliantSpend = compliantSpend.add(record.getAmount());
            } else {
                if (record.getComplianceStatus() == TagComplianceStatus.PARTIALLY_TAGGED) {
                    partialCount++;
                } else {
                    untaggedCount++;
                }
                Map<String, String> tags = jsonHelper.readTagsMap(record.getRawTagsJson());
                TagResolution resolution = smartTaggingService.resolveTags(record.getExternalResourceId(), tags);
                nonCompliantItems.add(new NonCompliantResourceItem(
                        record.getId(),
                        record.getExternalResourceId(),
                        record.getProvider(),
                        record.getAmount(),
                        record.getCurrency(),
                        record.getComplianceStatus(),
                        resolution.missingRequiredTags()
                ));
            }
        }

        long totalCount = allRecords.size();
        double complianceRate = totalCount == 0
                ? 100.0
                : Math.round((compliantCount * 10000.0) / totalCount) / 100.0;

        BigDecimal nonCompliantSpend = totalSpend.subtract(compliantSpend).setScale(4, RoundingMode.HALF_UP);

        return new TagComplianceResponse(
                totalCount,
                compliantCount,
                partialCount,
                untaggedCount,
                complianceRate,
                totalSpend.setScale(4, RoundingMode.HALF_UP),
                compliantSpend.setScale(4, RoundingMode.HALF_UP),
                nonCompliantSpend,
                nonCompliantItems
        );
    }

    @Transactional(readOnly = true)
    public SpendTrendResponse getTrends(
            TrendGranularity granularity,
            String team,
            String product,
            String environment,
            String costCenterCode,
            CloudProviderType provider,
            Instant periodStart,
            Instant periodEnd
    ) {
        List<CostAllocationEntity> allocations = allocationRepository.findFiltered(
                blankToNull(team),
                blankToNull(product),
                blankToNull(environment),
                blankToNull(costCenterCode),
                provider,
                periodStart,
                periodEnd
        );

        Map<String, BucketAccumulator> bucketsByDate = new TreeMap<>();
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (CostAllocationEntity allocation : allocations) {
            Instant anchor = allocation.getCostRecord().getPeriodStart();
            String bucket = formatTrendBucket(anchor, granularity);
            bucketsByDate.computeIfAbsent(bucket, ignored -> new BucketAccumulator())
                    .add(allocation.getAllocatedAmount());
            grandTotal = grandTotal.add(allocation.getAllocatedAmount());
        }

        List<SpendTrendPoint> points = new ArrayList<>(bucketsByDate.size());
        for (Map.Entry<String, BucketAccumulator> entry : bucketsByDate.entrySet()) {
            BucketAccumulator acc = entry.getValue();
            points.add(new SpendTrendPoint(
                    entry.getKey(),
                    acc.total.setScale(4, RoundingMode.HALF_UP),
                    acc.count
            ));
        }

        return new SpendTrendResponse(
                granularity,
                grandTotal.setScale(4, RoundingMode.HALF_UP),
                "USD",
                points
        );
    }

    @Transactional(readOnly = true)
    public CostReportFeedResponse buildReportFeed(
            String team,
            String product,
            String environment,
            String costCenterCode,
            CloudProviderType provider,
            Instant periodStart,
            Instant periodEnd
    ) {
        List<CostAllocationLineResponse> lines = queryAllocations(
                team, product, environment, costCenterCode, provider, periodStart, periodEnd
        );
        BigDecimal totalAllocated = lines.stream()
                .map(CostAllocationLineResponse::allocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);

        return new CostReportFeedResponse(
                Instant.now(),
                lines.size(),
                totalAllocated,
                "USD",
                getComplianceReport(),
                lines
        );
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(
            String team,
            String product,
            String environment,
            String costCenterCode,
            CloudProviderType provider,
            Instant periodStart,
            Instant periodEnd
    ) {
        List<CostAllocationLineResponse> lines = queryAllocations(
                team, product, environment, costCenterCode, provider, periodStart, periodEnd
        );
        StringBuilder sb = new StringBuilder();
        sb.append("allocationId,costRecordId,externalResourceId,provider,resourceType,region,")
                .append("periodStart,periodEnd,originalAmount,currency,team,product,environment,")
                .append("costCenterCode,allocationPercentage,allocatedAmount,allocationSource,ruleName,complianceStatus\n");

        for (CostAllocationLineResponse line : lines) {
            sb.append(line.allocationId()).append(',')
                    .append(line.costRecordId()).append(',')
                    .append(escapeCsv(line.externalResourceId())).append(',')
                    .append(line.provider()).append(',')
                    .append(escapeCsv(line.resourceType())).append(',')
                    .append(escapeCsv(line.region())).append(',')
                    .append(line.periodStart()).append(',')
                    .append(line.periodEnd()).append(',')
                    .append(line.originalAmount()).append(',')
                    .append(escapeCsv(line.currency())).append(',')
                    .append(escapeCsv(line.team())).append(',')
                    .append(escapeCsv(line.product())).append(',')
                    .append(escapeCsv(line.environment())).append(',')
                    .append(escapeCsv(line.costCenterCode())).append(',')
                    .append(line.allocationPercentage()).append(',')
                    .append(line.allocatedAmount()).append(',')
                    .append(line.allocationSource()).append(',')
                    .append(escapeCsv(line.ruleName())).append(',')
                    .append(line.complianceStatus())
                    .append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportJson(
            String team,
            String product,
            String environment,
            String costCenterCode,
            CloudProviderType provider,
            Instant periodStart,
            Instant periodEnd
    ) {
        CostReportFeedResponse feed = buildReportFeed(
                team, product, environment, costCenterCode, provider, periodStart, periodEnd
        );
        return jsonHelper.writeJson(feed).getBytes(StandardCharsets.UTF_8);
    }

    private String formatTrendBucket(Instant timestamp, TrendGranularity granularity) {
        if (granularity == TrendGranularity.MONTHLY) {
            return YearMonth.from(timestamp.atOffset(ZoneOffset.UTC)).toString();
        }
        return LocalDate.ofInstant(timestamp, ZoneOffset.UTC).toString();
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private String extractDimensionKey(CostAllocationEntity allocation, GroupByDimension groupBy) {
        return switch (groupBy) {
            case TEAM -> allocation.getTeam();
            case PRODUCT -> allocation.getProduct();
            case ENVIRONMENT -> allocation.getEnvironment();
            case COST_CENTER -> allocation.getCostCenterCode();
            case PROVIDER -> allocation.getCostRecord().getProvider().name();
        };
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static final class BucketAccumulator {
        private BigDecimal total = BigDecimal.ZERO;
        private long count = 0;

        void add(BigDecimal amount) {
            total = total.add(amount);
            count++;
        }
    }
}
