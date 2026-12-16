package com.cloudoptima.cost.events;

import com.cloudoptima.cost.api.ApiDtos.BudgetThresholdAlertEvent;
import com.cloudoptima.cost.api.ApiDtos.CostAllocationLineResponse;
import com.cloudoptima.cost.service.JsonHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Kafka publisher emitting allocated cost feeds and budget alerts to downstream topics.
 */
@Component
@ConditionalOnProperty(name = "cloudoptima.cost.kafka.enabled", havingValue = "true")
public class KafkaAllocationEventPublisher implements AllocationEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonHelper jsonHelper;
    private final String allocationsTopic;
    private final String alertsTopic;

    public KafkaAllocationEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            JsonHelper jsonHelper,
            @Value("${cloudoptima.cost.kafka.allocations-topic:cloudoptima.cost.allocated}") String allocationsTopic,
            @Value("${cloudoptima.cost.kafka.alerts-topic:cloudoptima.cost.alerts}") String alertsTopic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonHelper = jsonHelper;
        this.allocationsTopic = allocationsTopic;
        this.alertsTopic = alertsTopic;
    }

    @Override
    public void publishAllocations(List<CostAllocationLineResponse> allocations) {
        for (CostAllocationLineResponse line : allocations) {
            kafkaTemplate.send(allocationsTopic, line.costCenterCode(), jsonHelper.writeJson(line));
        }
    }

    @Override
    public void publishBudgetAlerts(List<BudgetThresholdAlertEvent> alerts) {
        for (BudgetThresholdAlertEvent alert : alerts) {
            kafkaTemplate.send(alertsTopic, alert.costCenterCode(), jsonHelper.writeJson(alert));
        }
    }
}
