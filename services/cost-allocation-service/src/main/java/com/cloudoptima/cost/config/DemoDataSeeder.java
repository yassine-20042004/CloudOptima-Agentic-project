package com.cloudoptima.cost.config;

import com.cloudoptima.cost.dto.NormalizedCostEvent;
import com.cloudoptima.cost.dto.TeamBudgetRequest;
import com.cloudoptima.cost.service.CostAllocationService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/** Seeds a month of sample cloud spend for the Angular dashboard. */
@Component
@Profile("demo")
public class DemoDataSeeder implements CommandLineRunner {

    private final CostAllocationService costAllocationService;

    public DemoDataSeeder(CostAllocationService costAllocationService) {
        this.costAllocationService = costAllocationService;
    }

    @Override
    public void run(String... args) {
        if (!costAllocationService.getAllAllocations().isEmpty()) {
            return;
        }

        costAllocationService.upsertTeamBudget(new TeamBudgetRequest("payments", 5000.0, "USD", 80.0));
        costAllocationService.upsertTeamBudget(new TeamBudgetRequest("data", 8000.0, "USD", 80.0));
        costAllocationService.upsertTeamBudget(new TeamBudgetRequest("platform", 3500.0, "USD", 80.0));

        Instant now = Instant.now();
        for (int daysAgo = 29; daysAgo >= 0; daysAgo--) {
            Instant collectedAt = now.minus(daysAgo, ChronoUnit.DAYS);
            String day = collectedAt.toString().substring(0, 10);

            ingest("payments-" + day, "i-payments-" + day, "AWS", "EC2_INSTANCE", "eu-west-1",
                    "payments", "checkout", "prod", 100.0, collectedAt);
            ingest("data-" + day, "aks-ml-" + day, "AZURE", "VIRTUAL_MACHINE", "westeurope",
                    "data", "ml-pipeline", "prod", 180.0, collectedAt);
            ingest("platform-" + day, "eks-shared-" + day, "AWS", "EKS_CLUSTER", "eu-west-1",
                    "platform", "shared-platform", "prod", 260.0, collectedAt);

            if (daysAgo % 7 == 0) {
                ingest("untagged-" + day, "vol-orphan-" + day, "AWS", "EBS_VOLUME", "us-east-1",
                        null, null, null, 35.0, collectedAt);
            }
        }
    }

    private void ingest(String suffix, String resourceId, String provider, String resourceType, String region,
                        String team, String product, String environment, double amount, Instant collectedAt) {
        costAllocationService.processCostEvent(NormalizedCostEvent.builder()
                .eventId("demo-" + UUID.randomUUID())
                .idempotencyKey("demo-" + suffix)
                .externalResourceId(resourceId)
                .provider(provider)
                .resourceType(resourceType)
                .region(region)
                .owner(team)
                .teamTag(team)
                .productTag(product)
                .environmentTag(environment)
                .resourceState("running")
                .billingAmount(amount)
                .currency("USD")
                .usageQuantity(24.0)
                .usageUnit("Hrs")
                .cpuUtilization(42.0)
                .memoryUtilization(58.0)
                .attached(true)
                .collectedAt(collectedAt)
                .build());
    }
}
