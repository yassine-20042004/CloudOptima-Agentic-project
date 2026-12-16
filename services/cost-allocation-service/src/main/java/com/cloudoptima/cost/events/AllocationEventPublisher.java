package com.cloudoptima.cost.events;

import com.cloudoptima.cost.api.ApiDtos.BudgetThresholdAlertEvent;
import com.cloudoptima.cost.api.ApiDtos.CostAllocationLineResponse;
import java.util.List;

public interface AllocationEventPublisher {
    void publishAllocations(List<CostAllocationLineResponse> allocations);
    void publishBudgetAlerts(List<BudgetThresholdAlertEvent> alerts);
}
