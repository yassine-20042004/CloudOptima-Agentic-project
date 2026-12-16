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
}
