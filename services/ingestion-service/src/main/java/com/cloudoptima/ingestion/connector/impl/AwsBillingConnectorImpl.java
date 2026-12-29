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
public class AwsBillingConnectorImpl implements CloudProviderConnector {

    @Override
    public CloudProvider getSupportedProvider() {
        return CloudProvider.AWS;
    }

    @Override
    public List<RawCloudBillingDto> fetchBillingAndMetrics(String accountId, String lastCheckpointToken) {
        String token = "aws-chk-" + Instant.now().toEpochMilli();
        String acc = (accountId == null || accountId.isBlank()) ? "aws-prod-101" : accountId.trim();
        return List.of(
                // Profil stable : serveur peu utilisé (CPU < 10 % en permanence)
                RawCloudBillingDto.builder()
                        .externalResourceId("i-0a91f8c2e31b40123")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEC2:m5.2xlarge")
                        .region("eu-west-3")
                        .accountId(acc)
                        .owner("platform-sre")
                        .state("running")
                        .costAmount(vary(412.80, 0.02))
                        .currency("USD")
                        .usageAmount(vary(720.0, 0.01))
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(5.2, 1.2, 1.5, 8.5))
                        .memoryPercent(varyBounded(14.5, 1.5, 10.0, 20.0))
                        .storageGb(100.0)
                        .networkMbps(varyBounded(18.5, 4.0, 8.0, 32.0))
                        .attached(true)
                        .rawTags(Map.of("team", "checkout-squad", "env", "staging", "product", "payments"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : serveur de production actif (CPU >= 45 %)
                RawCloudBillingDto.builder()
                        .externalResourceId("i-0c44d1a9f72e81204")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEC2:c6i.xlarge")
                        .region("eu-west-3")
                        .accountId(acc)
                        .owner("core-api-lead")
                        .state("running")
                        .costAmount(vary(248.60, 0.02))
                        .currency("USD")
                        .usageAmount(vary(710.0, 0.01))
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(54.0, 2.5, 45.0, 65.0))
                        .memoryPercent(varyBounded(61.0, 2.5, 50.0, 72.0))
                        .storageGb(160.0)
                        .networkMbps(varyBounded(320.0, 35.0, 220.0, 460.0))
                        .attached(true)
                        .rawTags(Map.of("team", "core-platform", "env", "prod", "product", "api-core"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : disque EBS non attaché (inactif, attached=false, CPU/RAM=0)
                RawCloudBillingDto.builder()
                        .externalResourceId("vol-08812bc91a7745001")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEBS:gp3")
                        .region("eu-west-3")
                        .accountId(acc)
                        .owner("data-ops")
                        .state("available")
                        .costAmount(vary(89.50, 0.01))
                        .currency("USD")
                        .usageAmount(800.0)
                        .usageUnit("GB-Mo")
                        .cpuPercent(0.0)
                        .memoryPercent(0.0)
                        .storageGb(800.0)
                        .networkMbps(0.0)
                        .attached(false)
                        .rawTags(Map.of("team", "data-platform", "env", "dev", "product", "analytics-lake"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : instance GPU sous-utilisée (CPU < 10 % en permanence)
                RawCloudBillingDto.builder()
                        .externalResourceId("i-0gpu9918aa3300112")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEC2:p4d.24xlarge")
                        .region("us-east-1")
                        .accountId(acc)
                        .owner("ml-research")
                        .state("running")
                        .costAmount(vary(3890.00, 0.02))
                        .currency("USD")
                        .usageAmount(vary(120.0, 0.02))
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(3.4, 0.9, 1.5, 7.5))
                        .memoryPercent(varyBounded(8.5, 1.2, 5.0, 14.0))
                        .storageGb(500.0)
                        .networkMbps(varyBounded(42.0, 8.0, 15.0, 75.0))
                        .attached(true)
                        .rawTags(Map.of("team", "ai-labs", "env", "prod", "product", "inference"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : base de données RDS active
                RawCloudBillingDto.builder()
                        .externalResourceId("db-0912prod-orders-01")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonRDS:db.r6g.large")
                        .region("eu-west-3")
                        .accountId(acc)
                        .owner("dba-team")
                        .state("available")
                        .costAmount(vary(535.20, 0.02))
                        .currency("USD")
                        .usageAmount(720.0)
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(42.0, 2.5, 35.0, 52.0))
                        .memoryPercent(varyBounded(68.0, 2.0, 60.0, 76.0))
                        .storageGb(1000.0)
                        .networkMbps(varyBounded(185.0, 22.0, 120.0, 260.0))
                        .attached(true)
                        .rawTags(Map.of("team", "checkout-squad", "env", "prod", "product", "orders-db"))
                        .checkpointToken(token)
                        .build(),
                // Profil stable : nœud Kubernetes EKS actif
                RawCloudBillingDto.builder()
                        .externalResourceId("eks-node-07b3c12f")
                        .provider(CloudProvider.AWS)
                        .nativeServiceType("AmazonEKS:m6i.large")
                        .region("eu-central-1")
                        .accountId(acc)
                        .owner("k8s-platform")
                        .state("running")
                        .costAmount(vary(178.40, 0.02))
                        .currency("USD")
                        .usageAmount(vary(690.0, 0.01))
                        .usageUnit("Hours")
                        .cpuPercent(varyBounded(47.0, 2.5, 38.0, 58.0))
                        .memoryPercent(varyBounded(58.0, 2.5, 48.0, 68.0))
                        .storageGb(200.0)
                        .networkMbps(varyBounded(290.0, 30.0, 200.0, 400.0))
                        .attached(true)
                        .rawTags(Map.of("team", "core-platform", "env", "prod", "product", "k8s-cluster"))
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
