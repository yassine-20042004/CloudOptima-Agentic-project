package com.cloudoptima.cost.config;

import com.cloudoptima.cost.api.ApiDtos.CreateAllocationRuleRequest;
import com.cloudoptima.cost.api.ApiDtos.CreateCostCenterRequest;
import com.cloudoptima.cost.api.ApiDtos.IngestCostRecordRequest;
import com.cloudoptima.cost.domain.AllocationStrategy;
import com.cloudoptima.cost.domain.CloudProviderType;
import com.cloudoptima.cost.model.SplitShare;
import com.cloudoptima.cost.service.AllocationRuleService;
import com.cloudoptima.cost.service.CostAllocationEngineService;
import com.cloudoptima.cost.service.CostCenterService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Optional demo data seeder activated with the 'demo' Spring profile for live Swagger/Gateway testing.
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements CommandLineRunner {

    private final CostCenterService costCenterService;
    private final AllocationRuleService ruleService;
    private final CostAllocationEngineService engineService;

    public DemoDataSeeder(
            CostCenterService costCenterService,
            AllocationRuleService ruleService,
            CostAllocationEngineService engineService
    ) {
        this.costCenterService = costCenterService;
        this.ruleService = ruleService;
        this.engineService = engineService;
    }

    @Override
    public void run(String... args) {
        if (!costCenterService.listAll().isEmpty()) {
            return;
        }

        costCenterService.create(new CreateCostCenterRequest(
                "CC-PAYMENTS", "Payments Engineering", "FinTech", "Alice", new BigDecimal("5000.00"), "USD"
        ));
        costCenterService.create(new CreateCostCenterRequest(
                "CC-DATA", "Data & ML Platform", "AI/Data", "Salahedinne", new BigDecimal("8000.00"), "USD"
        ));
        costCenterService.create(new CreateCostCenterRequest(
                "CC-PLATFORM", "Core Cloud Platform", "Infrastructure", "Anas", new BigDecimal("3500.00"), "USD"
        ));

        ruleService.create(new CreateAllocationRuleRequest(
                "shared-eks-split",
                10,
                AllocationStrategy.SHARED_SPLIT,
                CloudProviderType.AWS,
                "EKS_CLUSTER",
                "eks-shared-",
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(
                        new SplitShare("payments", "checkout", "prod", "CC-PAYMENTS", new BigDecimal("60.00")),
                        new SplitShare("data", "ml-pipeline", "prod", "CC-DATA", new BigDecimal("40.00"))
                )
        ));

        Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
        Instant start = now.minus(24, ChronoUnit.HOURS);

        engineService.ingestAndAllocate(List.of(
                new IngestCostRecordRequest(
                        null, "i-0a1b2c3d-payments", CloudProviderType.AWS, "EC2_INSTANCE", "eu-west-1",
                        "alice", start, now, new BigDecimal("420.50"), "USD", "Compute", "Hrs", new BigDecimal("24"),
                        Map.of("Team", "payments", "Environment", "prod", "Product", "checkout")
                ),
                new IngestCostRecordRequest(
                        null, "eks-shared-core-01", CloudProviderType.AWS, "EKS_CLUSTER", "eu-west-1",
                        "platform", start, now, new BigDecimal("1000.00"), "USD", "Container", "Hrs", new BigDecimal("24"),
                        Map.of("Team", "platform", "Env", "production")
                ),
                new IngestCostRecordRequest(
                        null, "/subscriptions/sub1/aks-ml-gpu-node", CloudProviderType.AZURE, "VIRTUAL_MACHINE", "westeurope",
                        "data-ops", start, now, new BigDecimal("890.00"), "USD", "GPU Compute", "Hrs", new BigDecimal("24"),
                        Map.of("team", "data", "env", "prod", "app", "ml-pipeline")
                ),
                new IngestCostRecordRequest(
                        null, "vol-orphan-untagged-09", CloudProviderType.AWS, "EBS_VOLUME", "us-east-1",
                        null, start, now, new BigDecimal("65.00"), "USD", "Storage", "GB-Mo", new BigDecimal("500"),
                        Map.of()
                )
        ));
    }
}
