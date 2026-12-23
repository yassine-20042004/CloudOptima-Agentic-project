package com.cloudoptima.analytics.config;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.repository.AnomalyDetectionRepository;
import com.cloudoptima.analytics.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Initialise des données réalistes multi-cloud AWS/Azure dès le démarrage (si la base est vide),
 * en passant réellement chaque événement par les modèles Isolation Forest, VAE, GBM-LSTM et WasteScore.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyticsDataSeeder implements CommandLineRunner {

    private final AnalyticsService analyticsService;
    private final AnomalyDetectionRepository anomalyRepository;

    @Value("${cloudoptima.analytics.seed-enabled:true}")
    private boolean seedEnabled;

    @Override
    public void run(String... args) {
        if (!seedEnabled || anomalyRepository.count() > 0) {
            return;
        }
        log.info("Seeding initial multi-cloud analytics dataset through real IF/VAE & GBM-LSTM models...");
        List<NormalizedCostEvent> seedEvents = List.of(
                event("i-gpu-a100-01", "AWS", "GPU_INSTANCE", "eu-west-3", "ai-labs", "prod", 3890.0, 2.8, 7.2, true, "running"),
                event("az-gpu-nc24-02", "AZURE", "GPU_INSTANCE", "westeurope", "ai-labs", "staging", 2640.0, 4.5, 9.0, true, "running"),
                event("vol-unattached-01", "AWS", "STORAGE_DISK", "eu-west-1", "data-engineering", "dev", 245.0, 0.0, 0.0, false, "unattached"),
                event("snap-legacy-2025", "AWS", "SNAPSHOT", "eu-west-3", "data-engineering", "dev", 118.0, 0.0, 0.0, false, "obsolete"),
                event("vm-stopped-fin01", "AZURE", "COMPUTE_VM", "westeurope", "finops-core", "dev", 210.0, 0.0, 0.0, true, "deallocated"),
                event("eip-orphan-88", "AWS", "ELASTIC_IP", "us-east-1", "platform-ops", "dev", 36.0, 0.0, 0.0, false, "unassociated"),
                event("db-spike-prod07", "AZURE", "DATABASE", "westeurope", "finops-core", "prod", 1140.0, 62.0, 69.0, true, "running"),
                event("vm-drift-stg03", "AWS", "COMPUTE_VM", "eu-west-3", "platform-ops", "staging", 320.0, 7.4, 14.0, true, "running"),
                event("k8s-node-11", "AWS", "KUBERNETES_NODE", "eu-west-1", "platform-ops", "prod", 295.0, 18.0, 26.0, true, "running"),
                event("vm-healthy-01", "AWS", "COMPUTE_VM", "eu-west-3", "platform-ops", "prod", 178.0, 64.0, 68.0, true, "running"),
                event("db-healthy-02", "AZURE", "DATABASE", "westeurope", "data-engineering", "prod", 355.0, 58.0, 66.0, true, "running")
        );
        seedEvents.forEach(e -> {
            try {
                analyticsService.analyzeNormalizedEvent(e);
            } catch (Exception ex) {
                log.warn("Seed event [{}] failed: {}", e.getExternalResourceId(), ex.getMessage());
            }
        });

        analyticsService.generateForecast24h("ai-labs",
                List.of(3120.0, 3190.0, 3240.0, 3210.0, 3310.0, 3360.0, 3420.0, 3405.0, 3490.0, 3540.0));
        analyticsService.generateForecast24h("platform-ops",
                List.of(820.0, 835.0, 818.0, 845.0, 852.0, 840.0, 862.0, 858.0, 875.0, 870.0));
        analyticsService.generateForecast24h("finops-core",
                List.of(410.0, 418.0, 426.0, 421.0, 434.0, 439.0, 443.0, 450.0, 447.0, 458.0));

        log.info("Analytics seed completed: {} anomalies detected, 3 team 24h forecasts generated.",
                anomalyRepository.count());
    }

    private NormalizedCostEvent event(String id, String provider, String type, String region,
                                        String team, String env, double cost, double cpu, double mem,
                                        boolean attached, String state) {
        return NormalizedCostEvent.builder()
                .eventId("seed-" + id)
                .externalResourceId(id)
                .provider(provider)
                .resourceType(type)
                .region(region)
                .owner(team)
                .teamTag(team)
                .productTag("cloudoptima-demo")
                .environmentTag(env)
                .billingAmount(cost)
                .currency("USD")
                .cpuUtilization(cpu)
                .memoryUtilization(mem)
                .attached(attached)
                .resourceState(state)
                .collectedAt(Instant.now())
                .build();
    }
}
