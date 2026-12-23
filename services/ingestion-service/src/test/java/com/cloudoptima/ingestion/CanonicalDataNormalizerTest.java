package com.cloudoptima.ingestion;

import com.cloudoptima.ingestion.dto.RawCloudBillingDto;
import com.cloudoptima.ingestion.model.CloudProvider;
import com.cloudoptima.ingestion.model.NormalizedResourceRecord;
import com.cloudoptima.ingestion.model.ResourceType;
import com.cloudoptima.ingestion.normalizer.impl.CanonicalDataNormalizerImpl;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CanonicalDataNormalizerTest {

    @Test
    void shouldNormalizeAwsGpuAndEnrichTags() {
        CanonicalDataNormalizerImpl normalizer = new CanonicalDataNormalizerImpl();
        RawCloudBillingDto dto = RawCloudBillingDto.builder()
                .externalResourceId("i-gpu-001")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:p4d.24xlarge")
                .region("us-east-1")
                .costAmount(1500.0)
                .rawTags(Map.of("Team", "AI-Core", "Env", "Prod"))
                .checkpointToken("chk-1")
                .build();

        NormalizedResourceRecord record = normalizer.normalize(dto);

        assertEquals(ResourceType.GPU_INSTANCE, record.getResourceType());
        assertEquals("ai-core", record.getTeamTag());
        assertEquals("prod", record.getEnvironmentTag());
        assertNotNull(record.getIdempotencyKey());
    }

    @Test
    void shouldGenerateSameIdempotencyKeyAcrossDifferentCheckpointsSameUtcDay() {
        CanonicalDataNormalizerImpl normalizer = new CanonicalDataNormalizerImpl();
        RawCloudBillingDto firstCollection = RawCloudBillingDto.builder()
                .externalResourceId("i-0a91f8c2e31b40123")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.2xlarge")
                .region("eu-west-3")
                .costAmount(412.80)
                .checkpointToken("aws-chk-1000")
                .build();
        RawCloudBillingDto secondCollection = RawCloudBillingDto.builder()
                .externalResourceId("i-0a91f8c2e31b40123")
                .provider(CloudProvider.AWS)
                .nativeServiceType("AmazonEC2:m5.2xlarge")
                .region("eu-west-3")
                .costAmount(412.80)
                .checkpointToken("aws-chk-2000")
                .build();

        NormalizedResourceRecord firstRecord = normalizer.normalize(firstCollection);
        NormalizedResourceRecord secondRecord = normalizer.normalize(secondCollection);

        assertEquals(firstRecord.getIdempotencyKey(), secondRecord.getIdempotencyKey());
        assertEquals("aws-chk-1000", firstRecord.getCheckpointToken());
        assertEquals("aws-chk-2000", secondRecord.getCheckpointToken());
    }

    @Test
    void shouldNotClassifyGenericInstanceAsGpuButDetectAzureNcFamily() {
        CanonicalDataNormalizerImpl normalizer = new CanonicalDataNormalizerImpl();
        RawCloudBillingDto genericInstance = RawCloudBillingDto.builder()
                .externalResourceId("vm-generic-01")
                .provider(CloudProvider.AWS)
                .nativeServiceType("EC2:instance")
                .region("eu-west-3")
                .costAmount(50.0)
                .build();
        RawCloudBillingDto azureNcVm = RawCloudBillingDto.builder()
                .externalResourceId("vm-azure-nc-01")
                .provider(CloudProvider.AZURE)
                .nativeServiceType("Microsoft.Compute/virtualMachines:Standard_NC6")
                .region("westeurope")
                .costAmount(600.0)
                .build();
        RawCloudBillingDto azureNcSeriesV3 = RawCloudBillingDto.builder()
                .externalResourceId("vm-azure-nc-02")
                .provider(CloudProvider.AZURE)
                .nativeServiceType("Standard_NC24s_v3")
                .region("westeurope")
                .costAmount(1200.0)
                .build();

        assertEquals(ResourceType.COMPUTE_VM, normalizer.normalize(genericInstance).getResourceType());
        assertEquals(ResourceType.GPU_INSTANCE, normalizer.normalize(azureNcVm).getResourceType());
        assertEquals(ResourceType.GPU_INSTANCE, normalizer.normalize(azureNcSeriesV3).getResourceType());
    }
}
