package com.cloudoptima.ingestion.messaging.impl;

import com.cloudoptima.ingestion.dto.NormalizedCostEvent;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionKafkaProducerImpl implements IngestionKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${cloudoptima.kafka.topics.billing-normalized}")
    private String billingNormalizedTopic;

    @Override
    public void publishNormalizedCostEvent(NormalizedCostEvent event) {
        try {
            kafkaTemplate.send(billingNormalizedTopic, event.getExternalResourceId(), event);
            log.info("Kafka event published to [{}] for resource [{}]", billingNormalizedTopic, event.getExternalResourceId());
        } catch (Exception ex) {
            log.warn("Kafka broker unavailable during publish for resource [{}]: {}", event.getExternalResourceId(), ex.getMessage());
        }
    }
}
