package com.cloudoptima.analytics.recommender.impl;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.recommender.RightsizingRecommender;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Component
public class RightsizingRecommenderImpl implements RightsizingRecommender {

    @Override
    public Optional<RightsizingRecommendation> evaluate(NormalizedCostEvent event) {
        double cost = event.getBillingAmount() != null ? event.getBillingAmount() : 0.0;
        double cpu = event.getCpuUtilization() != null ? event.getCpuUtilization() : 0.0;
        String state = event.getResourceState() != null ? event.getResourceState().toLowerCase(Locale.ROOT) : "";
        boolean unattached = Boolean.FALSE.equals(event.getAttached());
        String env = event.getEnvironmentTag() != null ? event.getEnvironmentTag().toLowerCase(Locale.ROOT) : "unknown";

        if (unattached || "unassociated".equals(state)) {
            return Optional.of(RightsizingRecommendation.builder()
                    .resourceId(event.getExternalResourceId())
                    .provider(event.getProvider())
                    .resourceType(event.getResourceType())
                    .team(event.getTeamTag())
                    .environment(env)
                    .currentSpec(event.getResourceType() + " (unattached)")
                    .recommendedSpec("DELETE_AFTER_SNAPSHOT")
                    .recommendedAction("TERMINATE_ORPHAN")
                    .estimatedMonthlySavings(round2(cost))
                    .riskLevel("LOW")
                    .wasteScore(95.0)
                    .orphanResource(true)
                    .orphanReason("Unattached storage/IP resource generating idle cost")
                    .createdAt(Instant.now())
                    .build());
        }

        if ("deallocated".equals(state) || "stopped".equals(state)) {
            return Optional.of(RightsizingRecommendation.builder()
                    .resourceId(event.getExternalResourceId())
                    .provider(event.getProvider())
                    .resourceType(event.getResourceType())
                    .team(event.getTeamTag())
                    .environment(env)
                    .currentSpec("Stopped/Deallocated VM")
                    .recommendedSpec("SNAPSHOT_AND_ARCHIVE")
                    .recommendedAction("DELETE_SNAPSHOT")
                    .estimatedMonthlySavings(round2(cost * 0.85))
                    .riskLevel("LOW")
                    .wasteScore(88.0)
                    .orphanResource(true)
                    .orphanReason("VM stopped/deallocated incurring persistent disk charges")
                    .createdAt(Instant.now())
                    .build());
        }

        if (cpu < 15.0 && cost > 100.0) {
            String risk = "prod".equals(env) ? "HIGH" : "MEDIUM";
            double savings = cost * 0.50;
            return Optional.of(RightsizingRecommendation.builder()
                    .resourceId(event.getExternalResourceId())
                    .provider(event.getProvider())
                    .resourceType(event.getResourceType())
                    .team(event.getTeamTag())
                    .environment(env)
                    .currentSpec("Current Provisioned Instance (CPU " + cpu + "%)")
                    .recommendedSpec("Rightsize 1 tier down (-50% vCPU/RAM)")
                    .recommendedAction("DOWNSIZE")
                    .estimatedMonthlySavings(round2(savings))
                    .riskLevel(risk)
                    .wasteScore(76.0)
                    .orphanResource(false)
                    .orphanReason(null)
                    .createdAt(Instant.now())
                    .build());
        }

        return Optional.empty();
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
