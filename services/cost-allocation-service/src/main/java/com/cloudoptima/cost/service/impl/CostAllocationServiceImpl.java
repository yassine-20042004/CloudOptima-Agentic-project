package com.cloudoptima.cost.service.impl;

import com.cloudoptima.cost.dto.*;
import com.cloudoptima.cost.engine.AllocationEngine;
import com.cloudoptima.cost.messaging.CostKafkaProducer;
import com.cloudoptima.cost.messaging.CostRabbitProducer;
import com.cloudoptima.cost.model.CostAllocationRecord;
import com.cloudoptima.cost.model.TaggingRule;
import com.cloudoptima.cost.model.TeamBudget;
import com.cloudoptima.cost.repository.CostAllocationRepository;
import com.cloudoptima.cost.repository.TaggingRuleRepository;
import com.cloudoptima.cost.repository.TeamBudgetRepository;
import com.cloudoptima.cost.service.CostAllocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CostAllocationServiceImpl implements CostAllocationService {

    private final AllocationEngine allocationEngine;
    private final CostAllocationRepository allocationRepository;
    private final TaggingRuleRepository taggingRuleRepository;
    private final TeamBudgetRepository teamBudgetRepository;
    private final CostKafkaProducer kafkaProducer;
    private final CostRabbitProducer rabbitProducer;

    @Override
    @Transactional
    public CostAllocationRecord processCostEvent(NormalizedCostEvent event) {
        List<TaggingRule> activeRules = taggingRuleRepository.findByActiveTrue();
        CostAllocationRecord allocated = allocationEngine.allocateCost(event, activeRules);
        CostAllocationRecord saved = allocationRepository.save(allocated);

        boolean budgetExceeded = updateTeamBudgetSpend(saved.getTeam(), saved.getAllocatedCost());

        kafkaProducer.publishCostAllocated(CostAllocatedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .resourceId(saved.getResourceId())
                .provider(saved.getProvider())
                .team(saved.getTeam())
                .product(saved.getProduct())
                .environment(saved.getEnvironment())
                .costCenter(saved.getCostCenter())
                .allocatedCost(saved.getAllocatedCost())
                .wasteScore(saved.getWasteScore())
                .budgetExceeded(budgetExceeded)
                .allocatedAt(saved.getAllocatedAt())
                .build());

        return saved;
    }

    @Override
    public List<CostAllocationRecord> getAllAllocations() {
        return allocationRepository.findAll();
    }

    @Override
    public List<TeamCostBreakdownResponse> getTeamBreakdowns() {
        Map<String, List<CostAllocationRecord>> grouped = allocationRepository.findAll().stream()
                .collect(Collectors.groupingBy(CostAllocationRecord::getTeam));

        List<TeamCostBreakdownResponse> breakdowns = new ArrayList<>();
        for (Map.Entry<String, List<CostAllocationRecord>> entry : grouped.entrySet()) {
            String team = entry.getKey();
            List<CostAllocationRecord> items = entry.getValue();
            double totalSpend = items.stream().mapToDouble(CostAllocationRecord::getAllocatedCost).sum();
            double avgWaste = items.stream().mapToDouble(CostAllocationRecord::getWasteScore).average().orElse(0.0);

            double monthlyBudget = teamBudgetRepository.findByTeam(team)
                    .map(TeamBudget::getMonthlyBudget)
                    .orElse(5000.0);

            double utilPercent = monthlyBudget > 0 ? (totalSpend / monthlyBudget) * 100.0 : 0.0;

            breakdowns.add(TeamCostBreakdownResponse.builder()
                    .team(team)
                    .resourceCount(items.size())
                    .totalAllocatedCost(Math.round(totalSpend * 100.0) / 100.0)
                    .averageWasteScore(Math.round(avgWaste * 100.0) / 100.0)
                    .monthlyBudget(monthlyBudget)
                    .budgetUtilizationPercent(Math.round(utilPercent * 100.0) / 100.0)
                    .build());
        }
        return breakdowns;
    }

    @Override
    @Transactional
    public TaggingRule createTaggingRule(TaggingRuleRequest request) {
        TaggingRule rule = TaggingRule.builder()
                .ruleName(request.getRuleName())
                .resourcePattern(request.getResourcePattern())
                .targetTeam(request.getTargetTeam())
                .targetProduct(request.getTargetProduct())
                .targetCostCenter(request.getTargetCostCenter())
                .targetEnvironment(request.getTargetEnvironment())
                .priority(request.getPriority() != null ? request.getPriority() : 10)
                .active(true)
                .build();
        return taggingRuleRepository.save(rule);
    }

    @Override
    public List<TaggingRule> getAllTaggingRules() {
        return taggingRuleRepository.findAll();
    }

    @Override
    @Transactional
    public TeamBudget upsertTeamBudget(TeamBudgetRequest request) {
        TeamBudget budget = teamBudgetRepository.findByTeam(request.getTeam())
                .orElseGet(() -> TeamBudget.builder()
                        .team(request.getTeam())
                        .currentSpend(0.0)
                        .build());

        budget.setMonthlyBudget(request.getMonthlyBudget());
        budget.setCurrency(request.getCurrency() != null ? request.getCurrency() : "USD");
        budget.setAlertThresholdPercent(request.getAlertThresholdPercent() != null ? request.getAlertThresholdPercent() : 80.0);
        return teamBudgetRepository.save(budget);
    }

    @Override
    public List<TeamBudget> getAllBudgets() {
        return teamBudgetRepository.findAll();
    }

    @Override
    public void triggerAsyncRecalculation(String team, String reason) {
        rabbitProducer.enqueueRecalculation(CostRecalculationCommand.builder()
                .commandId(UUID.randomUUID().toString())
                .team(team)
                .reason(reason)
                .build());
    }

    @Override
    @Transactional
    public void recalculateTeamAllocations(String team) {
        List<CostAllocationRecord> records = allocationRepository.findByTeam(team);
        double total = records.stream().mapToDouble(CostAllocationRecord::getAllocatedCost).sum();
        teamBudgetRepository.findByTeam(team).ifPresent(budget -> {
            budget.setCurrentSpend(Math.round(total * 100.0) / 100.0);
            teamBudgetRepository.save(budget);
        });
    }

    private boolean updateTeamBudgetSpend(String team, Double delta) {
        TeamBudget budget = teamBudgetRepository.findByTeam(team)
                .orElseGet(() -> TeamBudget.builder()
                        .team(team)
                        .monthlyBudget(5000.0)
                        .currentSpend(0.0)
                        .currency("USD")
                        .alertThresholdPercent(80.0)
                        .build());
        double newSpend = budget.getCurrentSpend() + (delta != null ? delta : 0.0);
        budget.setCurrentSpend(Math.round(newSpend * 100.0) / 100.0);
        teamBudgetRepository.save(budget);
        return budget.getCurrentSpend() > budget.getMonthlyBudget();
    }
}
