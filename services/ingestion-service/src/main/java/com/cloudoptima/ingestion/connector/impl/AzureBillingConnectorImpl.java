package com.cloudoptima.ingestion.connector.impl;

import com.cloudoptima.ingestion.connector.CloudProviderConnector;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.CloudProvider;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class AzureBillingConnectorImpl implements CloudProviderConnector {

    @Override
    public CloudProvider getSupportedProvider() {
        return CloudProvider.AZURE;
    }

    @Override
    public List<RawCloudBillingDto> fetchBillingAndMetrics(String accountId, String lastCheckpointToken) {
        String token = "az-chk-" + Instant.now().toEpochMilli();
        String sub = (accountId == null || accountId.isBlank()) ? "az-sub-default" : accountId.trim();
        return List.of(
                // Profil stable : VM désallouée / inactive (reste inactive : CPU=0 %, RAM=0 %)
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + sub + "/resourceGroups/rg-core/providers/Microsoft.Compute/virtualMachines/vm-legacy-01")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Compute/virtualMachines:Standard_D8s_v3")
                        .region("francecentral")
                        .accountId(sub)
                        .owner("erp-team")
                        .state("deallocated")
                        .costAmount(vary(195.40, 0.01))
                        .currency("USD")
                        .usageAmount(0.0)
                        .usageUnit("Hours")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(256.0)
                        .networkMbps(0.0)
                        .attached(true)
                        .rawTags(Map.of("Team", "erp-core", "Environment", "dev", "Application", "billing-portal"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : VM GPU Azure NC6 active (CPU >= 36 %)
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + sub + "/resourceGroups/rg-ai/providers/Microsoft.Compute/virtualMachines/vm-gpu-nc6-01")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Compute/virtualMachines:Standard_NC6")
                        .region("westeurope")
                        .accountId(sub)
                        .owner("ml-ops")
                        .state("running")
                        .costAmount(vary(920.00, 0.02))
                        .currency("USD")
                        .usageAmount(vary(320.0, 0.02))
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(44.0, 2.5, 36.0, 54.0))
                        .memoryPercent(varyBounded(56.0, 2.5, 46.0, 66.0))
                        .storageGb(384.0)
                        .networkMbps(varyBounded(210.0, 25.0, 140.0, 300.0))
                        .attached(true)
                        .rawTags(Map.of("Team", "ai-labs", "Environment", "prod", "Application", "vision-training"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : disque managé non attaché (inactif, attached=false)
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + sub + "/resourceGroups/rg-data/providers/Microsoft.Compute/disks/disk-archive-04")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Compute/disks:Premium_LRS")
                        .region("francecentral")
                        .accountId(sub)
                        .owner("data-ops")
                        .state("unattached")
                        .costAmount(vary(112.80, 0.01))
                        .currency("USD")
                        .usageAmount(1024.0)
                        .usageUnit("GB-Mo")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(1024.0)
                        .networkMbps(0.0)
                        .attached(false)
                        .rawTags(Map.of("Team", "data-platform", "Environment", "staging", "Application", "etl-archive"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : base Azure SQL active
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + sub + "/resourceGroups/rg-core/providers/Microsoft.Sql/servers/sql-finance-01")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Sql/servers/databases:GP_Gen5_4")
                        .region("francecentral")
                        .accountId(sub)
                        .owner("finops-dba")
                        .state("online")
                        .costAmount(vary(640.50, 0.02))
                        .currency("USD")
                        .usageAmount(720.0)
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(37.0, 2.0, 30.0, 46.0))
                        .memoryPercent(varyBounded(62.0, 2.0, 54.0, 70.0))
                        .storageGb(512.0)
                        .networkMbps(varyBounded(165.0, 20.0, 110.0, 230.0))
                        .attached(true)
                        .rawTags(Map.of("Team", "erp-core", "Environment", "prod", "Application", "ledger-sql"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : IP publique non associée (inactive, attached=false)
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + sub + "/resourceGroups/rg-net/providers/Microsoft.Network/publicIPAddresses/pip-orphan-07")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Network/publicIPAddresses")
                        .region("westeurope")
                        .accountId(sub)
                        .owner("netops")
                        .state("unassociated")
                        .costAmount(vary(24.00, 0.01))
                        .currency("USD")
                        .usageAmount(720.0)
                        .usageUnit("Hours")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(0.0)
                        .networkMbps(0.0)
                        .attached(false)
                        .rawTags(Map.of("Team", "netops", "env", "staging", "product", "edge-gateway"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : cluster AKS actif
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + sub + "/resourceGroups/rg-aks/providers/Microsoft.ContainerService/managedClusters/aks-prod-01")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.ContainerService/managedClusters:AKS_Standard_D4s_v3")
                        .region("westeurope")
                        .accountId(sub)
                        .owner("cloud-platform")
                        .state("running")
                        .costAmount(vary(318.90, 0.02))
                        .currency("USD")
                        .usageAmount(vary(715.0, 0.01))
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(51.0, 2.5, 42.0, 62.0))
                        .memoryPercent(varyBounded(64.0, 2.5, 55.0, 74.0))
                        .storageGb(256.0)
                        .networkMbps(varyBounded(275.0, 28.0, 190.0, 370.0))
                        .attached(true)
                        .rawTags(Map.of("Team", "core-platform", "Environment", "prod", "Application", "aks-ingress"))
                        .checkpointToken(token)
                        .build()
        );
    }

    private double vary(double base, double ratio) {
        double factor = 1.0 + ThreadLocalRandom.current().nextDouble(-ratio, ratio);
        return Math.round(base * factor * 100.0) / 100.0;
    }

    private double varyBounded(double base, double delta, double min, double max) {
        double value = base + ThreadLocalRandom.current().nextDouble(-delta, delta);
        double clamped = Math.max(min, Math.min(max, value));
        return Math.round(clamped * 10.0) / 10.0;
    }
}
