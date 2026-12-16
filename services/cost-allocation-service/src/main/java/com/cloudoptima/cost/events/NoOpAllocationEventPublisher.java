package com.cloudoptima.cost.events;

import com.cloudoptima.cost.api.ApiDtos.BudgetThresholdAlertEvent;
import com.cloudoptima.cost.api.ApiDtos.CostAllocationLineResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Default no-op publisher used when Kafka is disabled for standalone local runs.
 */
@Component
@ConditionalOnProperty(name = "cloudoptima.cost.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class NoOpAllocationEventPublisher implements AllocationEventPublisher {

    @Override
    public void publishAllocations(List<CostAllocationLineResponse> allocations) {
        // No-op in standalone mode without Kafka broker.
    }

    @Override
    public void publishBudgetAlerts(List<BudgetThresholdAlertEvent> alerts) {
        // No-op in standalone mode without Kafka broker.
    }
}
