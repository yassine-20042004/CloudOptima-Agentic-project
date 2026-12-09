package com.cloudoptima.ingestion.connector.impl;

import com.cloudoptima.ingestion.connector.CloudProviderConnector;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.CloudProvider;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
public class AzureBillingConnectorImpl implements CloudProviderConnector {

    @Override
    public CloudProvider getSupportedProvider() {
        return CloudProvider.AZURE;
    }

    @Override
    public List<RawCloudBillingDto> fetchBillingAndMetrics(String accountId, String lastCheckpointToken) {
        String token = "az-chk-" + Instant.now().toEpochMilli();
        return List.of(
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + accountId + "/resourceGroups/rg-core/providers/Microsoft.Compute/virtualMachines/vm-legacy-01")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Compute/virtualMachines:Standard_D8s_v3")
                        .region("francecentral")
                        .accountId(accountId)
                        .owner("erp-team")
                        .state("deallocated")
                        .costAmount(195.40)
                        .currency("USD")
                        .usageAmount(720.0)
                        .usageUnit("Hours")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(256.0)
                        .attached(true)
                        .rawTags(Map.of("Team", "erp-core", "Environment", "dev", "Application", "billing-portal"))
                        .checkpointToken(token)
                        .build(),
                RawCloudBillingDto.builder()
                        .externalResourceId("/subscriptions/" + accountId + "/resourceGroups/rg-net/providers/Microsoft.Network/publicIPAddresses/pip-orphan-07")
                        .provider(CloudProvider.AZURE)
                        .nativeServiceType("Microsoft.Network/publicIPAddresses")
                        .region("westeurope")
                        .accountId(accountId)
                        .owner("netops")
                        .state("unassociated")
                        .costAmount(24.00)
                        .currency("USD")
                        .usageAmount(720.0)
                        .usageUnit("Hours")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(0.0)
                        .attached(false)
                        .rawTags(Map.of("env", "staging"))
                        .checkpointToken(token)
                        .build()
        );
    }
}
