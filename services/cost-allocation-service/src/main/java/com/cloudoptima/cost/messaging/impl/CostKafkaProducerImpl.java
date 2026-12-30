package com.cloudoptima.cost.messaging.impl;

import com.cloudoptima.cost.dto.CostAllocatedEvent;
import com.cloudoptima.cost.messaging.CostKafkaProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CostKafkaProducerImpl implements CostKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${cloudoptima.kafka.topics.cost-allocated}")
    private String costAllocatedTopic;

    @Value("${spring.kafka.listener.auto-startup:false}")
    private boolean kafkaEnabled;

    @Override
    public void publishCostAllocated(CostAllocatedEvent event) {
        if (!kafkaEnabled) {
            return;
        }
        try {
            kafkaTemplate.send(costAllocatedTopic, event.getTeam(), event);
            log.info("Kafka event published to [{}] for team [{}] resource [{}]",
                    costAllocatedTopic, event.getTeam(), event.getResourceId());
        } catch (Exception ex) {
            log.warn("Kafka unavailable while publishing cost allocation: {}", ex.getMessage());
        }
    }
}
