package com.cloudoptima.ingestion.connector.impl;

import com.cloudoptima.ingestion.connector.CloudProviderConnector;
import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.CloudProvider;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
public class AwsBillingConnectorImpl implements CloudProviderConnector {

    @Override
    public CloudProvider getSupportedProvider() {
        return CloudProvider.AWS;
    }

    @Override
    public List<RawCloudBillingDto> fetchBillingAndMetrics(String accountId, String lastCheckpointToken) {
        String token = "aws-chk-" + Instant.now().toEpochMilli();
        return List.of(
                RawCloudBillingDto.builder()
                        .externalResourceId("i-0a91f8c2e31b40123")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEC2:m5.2xlarge")
                        .region("eu-west-3")
                        .accountId(accountId)
                        .owner("platform-sre")
                        .state("running")
                        .costAmount(412.80)
                        .currency("USD")
                        .usageAmount(720.0)
                        .usageUnit("Hours")
                        .cpuPercent(6.2)
                        .memoryPercent(14.5)
                        .storageGb(100.0)
                        .attached(true)
                        .rawTags(Map.of("team", "checkout-squad", "env", "staging", "product", "payments"))
                        .checkpointToken(token)
                        .build(),
                RawCloudBillingDto.builder()
                        .externalResourceId("vol-08812bc91a7745001")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEBS:gp3")
                        .region("eu-west-3")
                        .accountId(accountId)
                        .owner("data-ops")
                        .state("available")
                        .costAmount(89.50)
                        .currency("USD")
                        .usageAmount(800.0)
                        .usageUnit("GB-Mo")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(800.0)
                        .attached(false)
                        .rawTags(Map.of("team", "data-platform", "env", "dev"))
                        .checkpointToken(token)
                        .build(),
                RawCloudBillingDto.builder()
                        .externalResourceId("i-0gpu9918aa3300112")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEC2:p4d.24xlarge")
                        .region("us-east-1")
                        .accountId(accountId)
                        .owner("ml-research")
                        .state("running")
                        .costAmount(3890.00)
                        .currency("USD")
                        .usageAmount(120.0)
                        .usageUnit("Hours")
                        .cpuPercent(3.1)
                        .memoryPercent(8.0)
                        .storageGb(500.0)
                        .attached(true)
                        .rawTags(Map.of("team", "ai-labs", "env", "prod", "product", "inference"))
                        .checkpointToken(token)
                        .build()
        );
    }
}
