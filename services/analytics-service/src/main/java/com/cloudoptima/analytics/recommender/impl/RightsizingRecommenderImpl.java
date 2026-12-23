package com.cloudoptima.analytics.recommender.impl;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.ResourceWasteScore;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.recommender.RightsizingRecommender;
import com.cloudoptima.analytics.recommender.WasteScoreCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Générateur de recommandations de rightsizing et de remédiation d'orphelins (EF-ANA-03, EF-ANA-05, EF-ANA-10).
 */
@Component
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class RightsizingRecommenderImpl implements RightsizingRecommender {

    private final WasteScoreCalculator wasteScoreCalculator;

    public RightsizingRecommenderImpl() {
        this(new WasteScoreCalculator());
    }

    @Override
    public Optional<RightsizingRecommendation> evaluate(NormalizedCostEvent event) {
        ResourceWasteScore ws = wasteScoreCalculator.calculate(event);
        double cost = event.getBillingAmount() != null ? event.getBillingAmount() : 0.0;
        double cpu = event.getCpuUtilization() != null ? event.getCpuUtilization() : 0.0;
        double mem = event.getMemoryUtilization() != null ? event.getMemoryUtilization() : cpu;
        String type = event.getResourceType() != null ? event.getResourceType().toUpperCase(Locale.ROOT) : "COMPUTE_VM";
        String env = event.getEnvironmentTag() != null ? event.getEnvironmentTag().toLowerCase(Locale.ROOT) : "unknown";

        if (Boolean.TRUE.equals(ws.getOrphanResource())) {
            String cat = ws.getOrphanCategory();
            return switch (cat) {
                case "UNASSOCIATED_IP" -> Optional.of(buildRec(event, env, type + " (unassociated)",
                        "RELEASE_ELASTIC_IP", "TERMINATE_ORPHAN", cost, "LOW",
                        ws.getOverallWasteScore(), 0.98, true, cat,
                        "Unassociated public/elastic IP generating idle reservation charges"));
                case "OBSOLETE_SNAPSHOT" -> Optional.of(buildRec(event, env, type + " (obsolete)",
                        "DELETE_OBSOLETE_SNAPSHOT", "DELETE_SNAPSHOT", cost, "LOW",
                        ws.getOverallWasteScore(), 0.95, true, cat,
                        "Obsolete snapshot no longer tied to an active recovery policy"));
                case "STOPPED_VM" -> Optional.of(buildRec(event, env, "Stopped/Deallocated VM",
                        "SNAPSHOT_AND_ARCHIVE", "DELETE_SNAPSHOT", cost * 0.85, "LOW",
                        ws.getOverallWasteScore(), 0.93, true, cat,
                        "VM stopped/deallocated incurring persistent disk & reservation charges"));
                default -> Optional.of(buildRec(event, env, type + " (unattached)",
                        "DELETE_AFTER_SNAPSHOT", "TERMINATE_ORPHAN", cost, "LOW",
                        ws.getOverallWasteScore(), 0.96, true, "UNATTACHED_DISK",
                        "Unattached storage volume generating idle capacity cost"));
            };
        }

        // Idle GPU instance -> high savings recommendation
        if ("GPU_INSTANCE".equals(type) && cpu < 15.0 && cost > 800.0) {
            String risk = "prod".equals(env) ? "HIGH" : "MEDIUM";
            double savings = cost * 0.72;
            return Optional.of(buildRec(event, env,
                    String.format(Locale.ROOT, "GPU Instance (CPU %.1f%%, MEM %.1f%%)", cpu, mem),
                    "Migrate to CPU compute or schedule auto-stop / Spot GPU",
                    "DOWNSIZE", savings, risk, ws.getOverallWasteScore(), 0.94,
                    false, null, null));
        }

        // Underutilized database
        if ("DATABASE".equals(type) && cpu < 20.0 && cost > 150.0) {
            String risk = "prod".equals(env) ? "HIGH" : "MEDIUM";
            double savings = cost * 0.42;
            return Optional.of(buildRec(event, env,
                    String.format(Locale.ROOT, "Database tier (CPU %.1f%%, MEM %.1f%%)", cpu, mem),
                    "Downsize DB instance class 1 tier & enable storage autoscaling",
                    "DOWNSIZE", savings, risk, ws.getOverallWasteScore(), 0.88,
                    false, null, null));
        }

        // Overprovisioned Kubernetes node
        if ("KUBERNETES_NODE".equals(type) && cpu < 25.0 && mem < 40.0 && cost > 120.0) {
            String risk = "prod".equals(env) ? "MEDIUM" : "LOW";
            double savings = cost * 0.45;
            return Optional.of(buildRec(event, env,
                    String.format(Locale.ROOT, "K8s Node (CPU %.1f%%, MEM %.1f%%)", cpu, mem),
                    "Consolidate pods & lower requests/limits (enable Cluster Autoscaler)",
                    "DOWNSIZE", savings, risk, ws.getOverallWasteScore(), 0.90,
                    false, null, null));
        }

        // General underutilized VM / compute instance
        if (cpu < 20.0 && cost > 100.0) {
            String risk = "prod".equals(env) ? "HIGH" : "LOW".equals(env) || "dev".equals(env) ? "LOW" : "MEDIUM";
            double savingsFactor = cpu < 10.0 ? 0.55 : 0.38;
            return Optional.of(buildRec(event, env,
                    String.format(Locale.ROOT, "Provisioned %s (CPU %.1f%%, MEM %.1f%%)", type, cpu, mem),
                    cpu < 10.0
                            ? "Rightsize 1-2 tiers down (-55% vCPU/RAM) or schedule off-hours stop"
                            : "Rightsize 1 tier down (-38% vCPU/RAM)",
                    "DOWNSIZE", cost * savingsFactor, risk, ws.getOverallWasteScore(), 0.87,
                    false, null, null));
        }

        return Optional.empty();
    }

    private RightsizingRecommendation buildRec(NormalizedCostEvent event, String env,
                                               String currentSpec, String recommendedSpec,
                                               String action, double savings, String risk,
                                               double wasteScore, double confidence,
                                               boolean orphan, String orphanCategory, String orphanReason) {
        return RightsizingRecommendation.builder()
                .resourceId(event.getExternalResourceId())
                .provider(event.getProvider())
                .resourceType(event.getResourceType())
                .team(event.getTeamTag())
                .environment(env)
                .currentSpec(currentSpec)
                .recommendedSpec(recommendedSpec)
                .recommendedAction(action)
                .estimatedMonthlySavings(round2(savings))
                .riskLevel(risk)
                .wasteScore(round2(wasteScore))
                .confidenceScore(round2(confidence))
                .orphanResource(orphan)
                .orphanCategory(orphanCategory)
                .orphanReason(orphanReason)
                .createdAt(Instant.now())
                .build();
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
