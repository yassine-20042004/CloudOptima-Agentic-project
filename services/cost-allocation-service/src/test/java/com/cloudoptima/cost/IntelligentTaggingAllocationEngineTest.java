package com.cloudoptima.cost;

import com.cloudoptima.cost.dto.NormalizedCostEvent;
import com.cloudoptima.cost.engine.impl.IntelligentTaggingAllocationEngineImpl;
import com.cloudoptima.cost.model.CostAllocationRecord;
import com.cloudoptima.cost.model.TaggingRule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IntelligentTaggingAllocationEngineTest {

    @Test
    void shouldApplyFallbackRuleAndCalculateWasteScore() {
        IntelligentTaggingAllocationEngineImpl engine = new IntelligentTaggingAllocationEngineImpl();
        TaggingRule rule = TaggingRule.builder()
                .ruleName("ebs-data-rule")
                .resourcePattern("vol-")
                .targetTeam("data-platform")
                .targetProduct("lakehouse")
                .targetCostCenter("CC-DATA-01")
                .targetEnvironment("dev")
                .priority(1)
                .active(true)
                .build();

        NormalizedCostEvent event = NormalizedCostEvent.builder()
                .externalResourceId("vol-08812bc91a7745001")
                .provider("AWS")
                .resourceType("STORAGE_DISK")
                .teamTag("shared-platform")
                .billingAmount(89.50)
                .cpuUtilization(0.0)
                .memoryUtilization(0.0)
                .attached(false)
                .resourceState("available")
                .build();

        CostAllocationRecord record = engine.allocateCost(event, List.of(rule));

        assertEquals("data-platform", record.getTeam());
        assertEquals("CC-DATA-01", record.getCostCenter());
        assertTrue(record.getWasteScore() >= 80.0);
    }
}
