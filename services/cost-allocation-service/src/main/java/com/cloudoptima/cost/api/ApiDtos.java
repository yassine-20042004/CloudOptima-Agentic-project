package com.cloudoptima.cost.api;

import com.cloudoptima.cost.domain.AllocationSource;
import com.cloudoptima.cost.domain.AllocationStrategy;
import com.cloudoptima.cost.domain.CloudProviderType;
import com.cloudoptima.cost.domain.GroupByDimension;
import com.cloudoptima.cost.domain.TagComplianceStatus;
import com.cloudoptima.cost.domain.TrendGranularity;
import com.cloudoptima.cost.model.SplitShare;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Request and response DTOs for the Cost Allocation REST API.
 */
public final class ApiDtos {

    private ApiDtos() {
    }

    public record CreateCostCenterRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotBlank String department,
            String owner,
            @NotNull @DecimalMin("0.00") BigDecimal monthlyBudget,
            String currency
    ) {
    }

    public record CostCenterResponse(
            Long id,
            String code,
            String name,
            String department,
            String owner,
            BigDecimal monthlyBudget,
            String currency,
            Instant createdAt
    ) {
    }

    public record CreateAllocationRuleRequest(
            @NotBlank String name,
            Integer priority,
            @NotNull AllocationStrategy strategy,
            CloudProviderType matchProvider,
            String matchResourceType,
            String matchResourcePrefix,
            String matchTagKey,
            String matchTagValue,
            String targetTeam,
            String targetProduct,
            String targetEnvironment,
            String costCenterCode,
            @Valid List<SplitShare> splitAllocations
    ) {
    }

    public record AllocationRuleResponse(
            Long id,
            String name,
            int priority,
            AllocationStrategy strategy,
            CloudProviderType matchProvider,
            String matchResourceType,
            String matchResourcePrefix,
            String matchTagKey,
            String matchTagValue,
            String targetTeam,
            String targetProduct,
            String targetEnvironment,
            String costCenterCode,
            List<SplitShare> splitAllocations,
            boolean active,
            Instant createdAt
    ) {
    }

    public record IngestCostRecordRequest(
            String idempotencyKey,
            @NotBlank String externalResourceId,
            @NotNull CloudProviderType provider,
            @NotBlank String resourceType,
            @NotBlank String region,
            String owner,
            @NotNull Instant periodStart,
            @NotNull Instant periodEnd,
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            String currency,
            @NotBlank String billingCategory,
            String usageUnit,
            BigDecimal usageQuantity,
            Map<String, String> tags
    ) {
    }

    public record BatchIngestRequest(
            @NotEmpty @Valid List<IngestCostRecordRequest> records
    ) {
    }

    public record CostAllocationLineResponse(
            Long allocationId,
            Long costRecordId,
            String externalResourceId,
            CloudProviderType provider,
            String resourceType,
            String region,
            Instant periodStart,
            Instant periodEnd,
            BigDecimal originalAmount,
            String currency,
            String team,
            String product,
            String environment,
            String costCenterCode,
            BigDecimal allocationPercentage,
            BigDecimal allocatedAmount,
            AllocationSource allocationSource,
            String ruleName,
            TagComplianceStatus complianceStatus
    ) {
    }

    public record IngestCostResultResponse(
            int processedRecords,
            int newlyCreatedRecords,
            int skippedDuplicates,
            int generatedAllocations,
            List<CostAllocationLineResponse> allocations
    ) {
    }

    public record ReallocateResponse(
            int evaluatedRecords,
            int generatedAllocations
    ) {
    }

    public record CostSummaryBucket(
            String key,
            BigDecimal totalAllocatedAmount,
            BigDecimal percentageOfTotal,
            long allocationCount,
            BigDecimal monthlyBudget,
            BigDecimal budgetUtilizationPercent
    ) {
    }

    public record CostSummaryResponse(
            GroupByDimension groupBy,
            BigDecimal grandTotal,
            String currency,
            List<CostSummaryBucket> breakdown
    ) {
    }

    public record NonCompliantResourceItem(
            Long costRecordId,
            String externalResourceId,
            CloudProviderType provider,
            BigDecimal amount,
            String currency,
            TagComplianceStatus complianceStatus,
            List<String> missingRequiredTags
    ) {
    }

    public record TagComplianceResponse(
            long totalRecords,
            long compliantRecords,
            long partiallyTaggedRecords,
            long untaggedRecords,
            double complianceRatePercent,
            BigDecimal totalSpend,
            BigDecimal compliantSpend,
            BigDecimal nonCompliantSpend,
            List<NonCompliantResourceItem> nonCompliantItems
    ) {
    }

    public record BudgetThresholdAlertEvent(
            String costCenterCode,
            String costCenterName,
            BigDecimal currentSpend,
            BigDecimal monthlyBudget,
            BigDecimal utilizationPercent,
            BigDecimal thresholdPercent,
            String currency,
            Instant triggeredAt
    ) {
    }

    public record SpendTrendPoint(
            String bucket,
            BigDecimal totalAllocatedAmount,
            long allocationCount
    ) {
    }

    public record SpendTrendResponse(
            TrendGranularity granularity,
            BigDecimal grandTotal,
            String currency,
            List<SpendTrendPoint> points
    ) {
    }

    public record CostReportFeedResponse(
            Instant generatedAt,
            int totalLines,
            BigDecimal totalAllocatedAmount,
            String currency,
            TagComplianceResponse complianceSummary,
            List<CostAllocationLineResponse> allocations
    ) {
    }

    public record ApiErrorResponse(
            Instant timestamp,
            int status,
            String error,
            String message,
            String path
    ) {
    }
}
