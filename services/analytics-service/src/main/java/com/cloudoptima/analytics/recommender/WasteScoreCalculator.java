package com.cloudoptima.analytics.recommender;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.ResourceWasteScore;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;

/**
 * Calculateur multi-critères du score de gaspillage (Waste Score 0-100) et classification des
 * 4 catégories de ressources orphelines exigées par EF-ANA-03 et EF-ANA-10 / CA-05 :
 * - UNATTACHED_DISK (disques non attachés)
 * - OBSOLETE_SNAPSHOT (snapshots obsolètes)
 * - STOPPED_VM (VMs arrêtées / déallouées)
 * - UNASSOCIATED_IP (IPs non associées)
 */
@Component
public class WasteScoreCalculator {

    public static String classifyOrphanCategory(NormalizedCostEvent event) {
        String type = safeUpper(event.getResourceType());
        String state = safeLower(event.getResourceState());
        boolean unattached = Boolean.FALSE.equals(event.getAttached());

        if (state.contains("unassociated") || ("ELASTIC_IP".equals(type) && unattached)) {
            return "UNASSOCIATED_IP";
        }
        if (type.contains("SNAPSHOT") || state.contains("obsolete") || state.contains("expired")) {
            return "OBSOLETE_SNAPSHOT";
        }
        if (state.contains("stopped") || state.contains("deallocated") || state.contains("terminated_idle")) {
            return "STOPPED_VM";
        }
        if (unattached || state.contains("unattached") || state.contains("available_unused")) {
            return "UNATTACHED_DISK";
        }
        return null;
    }

    public static double estimateBaselineCost(String resourceType) {
        String type = safeUpper(resourceType);
        return switch (type) {
            case "GPU_INSTANCE" -> 1200.0;
            case "DATABASE" -> 350.0;
            case "KUBERNETES_NODE" -> 280.0;
            case "STORAGE_DISK" -> 50.0;
            case "SNAPSHOT" -> 25.0;
            case "ELASTIC_IP" -> 5.0;
            default -> 180.0;
        };
    }

    public ResourceWasteScore calculate(NormalizedCostEvent event) {
        double cost = event.getBillingAmount() != null ? Math.max(0.0, event.getBillingAmount()) : 0.0;
        double cpu = event.getCpuUtilization() != null ? clamp(event.getCpuUtilization(), 0.0, 100.0) : 0.0;
        double mem = event.getMemoryUtilization() != null ? clamp(event.getMemoryUtilization(), 0.0, 100.0) : cpu;
        String env = event.getEnvironmentTag() != null ? event.getEnvironmentTag().toLowerCase(Locale.ROOT) : "unknown";
        String type = safeUpper(event.getResourceType());

        String orphanCategory = classifyOrphanCategory(event);
        boolean isOrphan = orphanCategory != null;

        // 1. Composante CPU waste (0-100) : ressources compute avec faible CPU -> gaspillage élevé
        double cpuWaste;
        if (isOrphan || isStorageOrNetwork(type)) {
            cpuWaste = isOrphan ? 100.0 : 20.0;
        } else {
            cpuWaste = clamp((100.0 - cpu) * (cpu < 15.0 ? 1.0 : cpu < 35.0 ? 0.75 : 0.35), 0.0, 100.0);
        }

        // 2. Composante mémoire waste (0-100)
        double memWaste;
        if (isOrphan || isStorageOrNetwork(type)) {
            memWaste = isOrphan ? 100.0 : 20.0;
        } else {
            memWaste = clamp((100.0 - mem) * (mem < 20.0 ? 1.0 : mem < 40.0 ? 0.70 : 0.35), 0.0, 100.0);
        }

        // 3. Pénalité orpheline (0 ou 100)
        double orphanPenalty = isOrphan ? 100.0 : 0.0;

        // 4. Composante ratio coût / baseline (0-100)
        double baseline = estimateBaselineCost(type);
        double costRatio = baseline > 0 ? cost / baseline : 1.0;
        double costRatioScore = clamp(Math.max(0.0, (costRatio - 1.0) * 35.0), 0.0, 100.0);

        // Score global pondéré
        double overall;
        if (isOrphan) {
            overall = switch (orphanCategory) {
                case "UNASSOCIATED_IP", "UNATTACHED_DISK" -> 95.0;
                case "OBSOLETE_SNAPSHOT" -> 92.0;
                default -> 88.0; // STOPPED_VM
            };
        } else {
            overall = 0.40 * cpuWaste + 0.20 * memWaste + 0.25 * costRatioScore + 0.15 * orphanPenalty;
            if ("GPU_INSTANCE".equals(type) && cpu < 10.0 && cost > 1000.0) {
                overall = Math.max(overall, 93.0);
            } else if ("dev".equals(env) || "staging".equals(env) || "test".equals(env)) {
                overall = Math.min(100.0, overall + 6.0);
            }
        }
        overall = round2(clamp(overall, 0.0, 100.0));

        double estimatedWaste = round2(isOrphan
                ? ("STOPPED_VM".equals(orphanCategory) ? cost * 0.85 : cost)
                : cost * (overall / 100.0) * 0.65);

        String wasteLevel = overall >= 80.0 ? "CRITICAL"
                : overall >= 60.0 ? "HIGH"
                : overall >= 35.0 ? "MEDIUM"
                : "LOW";

        return ResourceWasteScore.builder()
                .resourceId(event.getExternalResourceId())
                .provider(event.getProvider())
                .resourceType(event.getResourceType())
                .team(event.getTeamTag() != null ? event.getTeamTag() : "unassigned")
                .environment(env)
                .billingAmount(round2(cost))
                .cpuUtilization(round2(cpu))
                .memoryUtilization(round2(mem))
                .cpuWasteScore(round2(cpuWaste))
                .memoryWasteScore(round2(memWaste))
                .orphanPenalty(round2(orphanPenalty))
                .costRatioScore(round2(costRatioScore))
                .overallWasteScore(overall)
                .estimatedMonthlyWaste(estimatedWaste)
                .wasteLevel(wasteLevel)
                .orphanResource(isOrphan)
                .orphanCategory(orphanCategory)
                .evaluatedAt(Instant.now())
                .build();
    }

    private static boolean isStorageOrNetwork(String type) {
        return "STORAGE_DISK".equals(type) || "SNAPSHOT".equals(type) || "ELASTIC_IP".equals(type);
    }

    private static String safeUpper(String s) {
        return s != null ? s.toUpperCase(Locale.ROOT) : "COMPUTE_VM";
    }

    private static String safeLower(String s) {
        return s != null ? s.toLowerCase(Locale.ROOT) : "";
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
