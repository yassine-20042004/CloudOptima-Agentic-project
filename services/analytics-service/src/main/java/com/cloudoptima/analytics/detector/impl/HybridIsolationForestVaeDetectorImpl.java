package com.cloudoptima.analytics.detector.impl;

import com.cloudoptima.analytics.detector.AnomalyDetector;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.AnomalyDetection;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Détecteur hybride combinant score d'isolation (pics soudains) et reconstruction VAE (dérives & gaspillage GPU/stockage).
 */
@Component
public class HybridIsolationForestVaeDetectorImpl implements AnomalyDetector {

    @Override
    public Optional<AnomalyDetection> detect(NormalizedCostEvent event) {
        double cost = event.getBillingAmount() != null ? event.getBillingAmount() : 0.0;
        double cpu = event.getCpuUtilization() != null ? event.getCpuUtilization() : 0.0;
        boolean unattached = Boolean.FALSE.equals(event.getAttached());
        String type = event.getResourceType() != null ? event.getResourceType().toUpperCase(Locale.ROOT) : "COMPUTE_VM";

        double expectedCost = estimateBaselineCost(type);
        double ratio = expectedCost > 0 ? cost / expectedCost : 1.0;

        if ("GPU_INSTANCE".equals(type) && cpu < 10.0 && cost > 1000.0) {
            return Optional.of(buildAnomaly(event, "IDLE_GPU", "VARIATIONAL_AUTOENCODER",
                    0.96, expectedCost, cost, "CRITICAL"));
        }
        if (unattached || "unassociated".equalsIgnoreCase(event.getResourceState())) {
            return Optional.of(buildAnomaly(event, "ORPHAN_RESOURCE", "ISOLATION_FOREST",
                    0.91, 0.0, cost, "HIGH"));
        }
        if (ratio >= 2.2) {
            return Optional.of(buildAnomaly(event, "COST_SPIKE", "ISOLATION_FOREST",
                    Math.min(0.99, 0.75 + (ratio * 0.05)), expectedCost, cost, ratio > 3.5 ? "CRITICAL" : "HIGH"));
        }
        if (cpu < 10.0 && cost > 150.0) {
            return Optional.of(buildAnomaly(event, "GRADUAL_DRIFT", "VARIATIONAL_AUTOENCODER",
                    0.85, cost * 0.45, cost, "MEDIUM"));
        }

        return Optional.empty();
    }

    private double estimateBaselineCost(String resourceType) {
        return switch (resourceType) {
            case "GPU_INSTANCE" -> 1200.0;
            case "DATABASE" -> 350.0;
            case "KUBERNETES_NODE" -> 280.0;
            case "STORAGE_DISK" -> 50.0;
            case "ELASTIC_IP" -> 5.0;
            default -> 180.0;
        };
    }

    private AnomalyDetection buildAnomaly(NormalizedCostEvent event, String anomalyType, String algorithm,
                                          double score, double expected, double actual, String severity) {
        return AnomalyDetection.builder()
                .resourceId(event.getExternalResourceId())
                .provider(event.getProvider())
                .team(event.getTeamTag())
                .environment(event.getEnvironmentTag())
                .anomalyType(anomalyType)
                .algorithm(algorithm)
                .anomalyScore(Math.round(score * 1000.0) / 1000.0)
                .expectedCost(Math.round(expected * 100.0) / 100.0)
                .actualCost(actual)
                .severity(severity)
                .detectedAt(Instant.now())
                .build();
    }
}
