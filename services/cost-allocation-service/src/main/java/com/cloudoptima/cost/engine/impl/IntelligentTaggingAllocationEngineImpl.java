package com.cloudoptima.cost.engine.impl;

import com.cloudoptima.cost.dto.NormalizedCostEvent;
import com.cloudoptima.cost.engine.AllocationEngine;
import com.cloudoptima.cost.model.CostAllocationRecord;
import com.cloudoptima.cost.model.TaggingRule;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Component
public class IntelligentTaggingAllocationEngineImpl implements AllocationEngine {

    @Override
    public CostAllocationRecord allocateCost(NormalizedCostEvent event, List<TaggingRule> activeRules) {
        String team = event.getTeamTag();
        String product = event.getProductTag();
        String env = event.getEnvironmentTag();
        String costCenter = "CC-GENERAL";
        String ruleApplied = "EXPLICIT_TAG";
        double confidence = 0.98;
        boolean untaggedFallback = false;

        boolean hasExplicitTeam = team != null && !team.isBlank() && !"shared-platform".equalsIgnoreCase(team);
        if (!hasExplicitTeam && activeRules != null) {
            TaggingRule matchedRule = activeRules.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getActive()))
                    .sorted(Comparator.comparingInt(r -> r.getPriority() != null ? r.getPriority() : 100))
                    .filter(r -> event.getExternalResourceId().toLowerCase(Locale.ROOT)
                            .contains(r.getResourcePattern().toLowerCase(Locale.ROOT)))
                    .findFirst()
                    .orElse(null);

            if (matchedRule != null) {
                team = matchedRule.getTargetTeam();
                product = matchedRule.getTargetProduct();
                costCenter = matchedRule.getTargetCostCenter();
                if (matchedRule.getTargetEnvironment() != null) {
                    env = matchedRule.getTargetEnvironment();
                }
                ruleApplied = "RULE:" + matchedRule.getRuleName();
                confidence = 0.88;
            } else {
                team = "shared-platform";
                product = product != null ? product : "core-infra";
                env = env != null ? env : "unknown";
                costCenter = "CC-SHARED";
                ruleApplied = "SHARED_POOL_FALLBACK";
                confidence = 0.55;
                untaggedFallback = true;
            }
        } else {
            costCenter = "CC-" + (team != null ? team.toUpperCase(Locale.ROOT).replace("-", "_") : "GENERAL");
        }

        double rawCost = event.getBillingAmount() != null ? event.getBillingAmount() : 0.0;
        double wasteScore = computeWasteScore(event);

        return CostAllocationRecord.builder()
                .resourceId(event.getExternalResourceId())
                .provider(event.getProvider())
                .resourceType(event.getResourceType())
                .team(team)
                .product(product)
                .environment(env)
                .costCenter(costCenter)
                .rawCost(rawCost)
                .allocatedCost(rawCost)
                .currency(event.getCurrency() != null ? event.getCurrency() : "USD")
                .allocationRule(ruleApplied)
                .wasteScore(wasteScore)
                .taggingConfidence(confidence)
                .untaggedFallback(untaggedFallback)
                .billingPeriod(YearMonth.now().toString())
                .allocatedAt(event.getCollectedAt() != null ? event.getCollectedAt() : Instant.now())
                .build();
    }

    @Override
    public double computeWasteScore(NormalizedCostEvent event) {
        double score = 0.0;
        if (Boolean.FALSE.equals(event.getAttached())) {
            score += 65.0;
        }
        String state = event.getResourceState() != null ? event.getResourceState().toLowerCase(Locale.ROOT) : "";
        if ("deallocated".equals(state) || "stopped".equals(state) || "unassociated".equals(state)) {
            score += 55.0;
        }
        double cpu = event.getCpuUtilization() != null ? event.getCpuUtilization() : 0.0;
        double mem = event.getMemoryUtilization() != null ? event.getMemoryUtilization() : 0.0;
        if (cpu < 10.0) {
            score += 25.0;
        } else if (cpu < 25.0) {
            score += 12.0;
        }
        if (mem < 20.0) {
            score += 15.0;
        }
        return Math.min(100.0, Math.round(score * 100.0) / 100.0);
    }
}
