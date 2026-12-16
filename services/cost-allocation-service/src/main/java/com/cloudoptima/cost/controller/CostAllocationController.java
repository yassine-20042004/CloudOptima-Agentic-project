package com.cloudoptima.cost.controller;

import com.cloudoptima.cost.dto.*;
import com.cloudoptima.cost.model.CostAllocationRecord;
import com.cloudoptima.cost.model.TaggingRule;
import com.cloudoptima.cost.model.TeamBudget;
import com.cloudoptima.cost.service.CostAllocationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cost")
@RequiredArgsConstructor
public class CostAllocationController {

    private final CostAllocationService costAllocationService;

    @PostMapping("/allocate")
    public ResponseEntity<CostAllocationRecord> allocateCost(@RequestBody NormalizedCostEvent event) {
        return ResponseEntity.status(HttpStatus.CREATED).body(costAllocationService.processCostEvent(event));
    }

    @GetMapping("/allocations")
    public ResponseEntity<List<CostAllocationRecord>> getAllocations() {
        return ResponseEntity.ok(costAllocationService.getAllAllocations());
    }

    @GetMapping("/breakdown/teams")
    public ResponseEntity<List<TeamCostBreakdownResponse>> getTeamBreakdowns() {
        return ResponseEntity.ok(costAllocationService.getTeamBreakdowns());
    }

    @PostMapping("/rules")
    public ResponseEntity<TaggingRule> createRule(@Valid @RequestBody TaggingRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(costAllocationService.createTaggingRule(request));
    }

    @GetMapping("/rules")
    public ResponseEntity<List<TaggingRule>> getRules() {
        return ResponseEntity.ok(costAllocationService.getAllTaggingRules());
    }

    @PostMapping("/budgets")
    public ResponseEntity<TeamBudget> upsertBudget(@Valid @RequestBody TeamBudgetRequest request) {
        return ResponseEntity.ok(costAllocationService.upsertTeamBudget(request));
    }

    @GetMapping("/budgets")
    public ResponseEntity<List<TeamBudget>> getBudgets() {
        return ResponseEntity.ok(costAllocationService.getAllBudgets());
    }

    @PostMapping("/recalculate/{team}")
    public ResponseEntity<Map<String, String>> triggerRecalculation(
            @PathVariable String team,
            @RequestParam(defaultValue = "Manual recalculation") String reason) {
        costAllocationService.triggerAsyncRecalculation(team, reason);
        return ResponseEntity.accepted().body(Map.of(
                "status", "QUEUED_IN_RABBITMQ",
                "team", team,
                "reason", reason
        ));
    }
}
