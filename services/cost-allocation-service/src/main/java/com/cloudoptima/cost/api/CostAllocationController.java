package com.cloudoptima.cost.api;

import com.cloudoptima.cost.api.ApiDtos.AllocationRuleResponse;
import com.cloudoptima.cost.api.ApiDtos.BatchIngestRequest;
import com.cloudoptima.cost.api.ApiDtos.CostAllocationLineResponse;
import com.cloudoptima.cost.api.ApiDtos.CostCenterResponse;
import com.cloudoptima.cost.api.ApiDtos.CostSummaryResponse;
import com.cloudoptima.cost.api.ApiDtos.CreateAllocationRuleRequest;
import com.cloudoptima.cost.api.ApiDtos.CreateCostCenterRequest;
import com.cloudoptima.cost.api.ApiDtos.IngestCostRecordRequest;
import com.cloudoptima.cost.api.ApiDtos.IngestCostResultResponse;
import com.cloudoptima.cost.api.ApiDtos.ReallocateResponse;
import com.cloudoptima.cost.api.ApiDtos.SpendTrendResponse;
import com.cloudoptima.cost.api.ApiDtos.TagComplianceResponse;
import com.cloudoptima.cost.domain.CloudProviderType;
import com.cloudoptima.cost.domain.GroupByDimension;
import com.cloudoptima.cost.domain.ReportFormat;
import com.cloudoptima.cost.domain.TrendGranularity;
import com.cloudoptima.cost.service.AllocationRuleService;
import com.cloudoptima.cost.service.CostAllocationEngineService;
import com.cloudoptima.cost.service.CostCenterService;
import com.cloudoptima.cost.service.CostReportingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * REST endpoints for cost center management, allocation rules, cost ingestion, and showback reporting.
 */
@RestController("costAllocationV2Controller")
@RequestMapping("/api/cost/v2")
@Tag(name = "Cost Allocation", description = "Multi-cloud cost allocation, smart tagging, and showback API")
public class CostAllocationController {

    private final CostCenterService costCenterService;
    private final AllocationRuleService ruleService;
    private final CostAllocationEngineService engineService;
    private final CostReportingService reportingService;

    public CostAllocationController(
            CostCenterService costCenterService,
            AllocationRuleService ruleService,
            CostAllocationEngineService engineService,
            CostReportingService reportingService
    ) {
        this.costCenterService = costCenterService;
        this.ruleService = ruleService;
        this.engineService = engineService;
        this.reportingService = reportingService;
    }

    @PostMapping("/centers")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a business unit cost center with monthly budget")
    public CostCenterResponse createCostCenter(@Valid @RequestBody CreateCostCenterRequest request) {
        return costCenterService.create(request);
    }

    @GetMapping("/centers")
    @Operation(summary = "List all registered cost centers")
    public List<CostCenterResponse> listCostCenters() {
        return costCenterService.listAll();
    }

    @GetMapping("/centers/{code}")
    @Operation(summary = "Get a cost center by code")
    public CostCenterResponse getCostCenter(@PathVariable String code) {
        return costCenterService.getByCode(code);
    }

    @PostMapping("/rules")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a smart tagging, pattern, or shared-split allocation rule")
    public AllocationRuleResponse createRule(@Valid @RequestBody CreateAllocationRuleRequest request) {
        return ruleService.create(request);
    }

    @GetMapping("/rules")
    @Operation(summary = "List all allocation rules ordered by priority")
    public List<AllocationRuleResponse> listRules() {
        return ruleService.listAll();
    }

    @PutMapping("/rules/{id}/toggle")
    @Operation(summary = "Enable or disable an allocation rule")
    public AllocationRuleResponse toggleRule(@PathVariable Long id, @RequestParam boolean active) {
        return ruleService.setActive(id, active);
    }

    @PostMapping("/records")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ingest and allocate a single cloud cost record idempotently")
    public IngestCostResultResponse ingestSingle(@Valid @RequestBody IngestCostRecordRequest request) {
        return engineService.ingestAndAllocate(List.of(request));
    }

    @PostMapping("/records/batch")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ingest and allocate a batch of cloud cost records idempotently")
    public IngestCostResultResponse ingestBatch(@Valid @RequestBody BatchIngestRequest request) {
        return engineService.ingestAndAllocate(request.records());
    }

    @PostMapping("/reallocate")
    @Operation(summary = "Re-evaluate existing cost records against updated rules")
    public ReallocateResponse reallocate(@RequestParam(defaultValue = "true") boolean onlyUnallocated) {
        return engineService.reallocate(onlyUnallocated);
    }

    @GetMapping("/allocations")
    @Operation(summary = "Query imputed cost allocations with optional filters")
    public List<CostAllocationLineResponse> queryAllocations(
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String product,
            @RequestParam(required = false) String environment,
            @RequestParam(required = false) String costCenterCode,
            @RequestParam(required = false) CloudProviderType provider,
            @RequestParam(required = false) Instant periodStart,
            @RequestParam(required = false) Instant periodEnd
    ) {
        return reportingService.queryAllocations(
                team, product, environment, costCenterCode, provider, periodStart, periodEnd
        );
    }

    @GetMapping("/summary")
    @Operation(summary = "Get aggregated spend breakdown by team, product, environment, cost center, or provider")
    public CostSummaryResponse getSummary(
            @RequestParam(defaultValue = "TEAM") GroupByDimension groupBy,
            @RequestParam(required = false) Instant periodStart,
            @RequestParam(required = false) Instant periodEnd
    ) {
        return reportingService.getSummary(groupBy, periodStart, periodEnd);
    }

    @GetMapping("/compliance")
    @Operation(summary = "Get minimal tag policy compliance report (team and environment)")
    public TagComplianceResponse getTagCompliance() {
        return reportingService.getComplianceReport();
    }

    @GetMapping("/trends")
    @Operation(summary = "Get daily or monthly spend trend feed")
    public SpendTrendResponse getTrends(
            @RequestParam(defaultValue = "DAILY") TrendGranularity granularity,
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String product,
            @RequestParam(required = false) String environment,
            @RequestParam(required = false) String costCenterCode,
            @RequestParam(required = false) CloudProviderType provider,
            @RequestParam(required = false) Instant periodStart,
            @RequestParam(required = false) Instant periodEnd
    ) {
        return reportingService.getTrends(
                granularity, team, product, environment, costCenterCode, provider, periodStart, periodEnd
        );
    }

    @GetMapping("/reports/export")
    @Operation(summary = "Export cost allocation and compliance report feed in JSON or CSV format")
    public ResponseEntity<byte[]> exportReport(
            @RequestParam(defaultValue = "JSON") ReportFormat format,
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String product,
            @RequestParam(required = false) String environment,
            @RequestParam(required = false) String costCenterCode,
            @RequestParam(required = false) CloudProviderType provider,
            @RequestParam(required = false) Instant periodStart,
            @RequestParam(required = false) Instant periodEnd
    ) {
        if (format == ReportFormat.CSV) {
            byte[] csv = reportingService.exportCsv(
                    team, product, environment, costCenterCode, provider, periodStart, periodEnd
            );
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cost-allocation-report.csv\"")
                    .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                    .body(csv);
        }

        byte[] json = reportingService.exportJson(
                team, product, environment, costCenterCode, provider, periodStart, periodEnd
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cost-allocation-report.json\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(json);
    }
}
