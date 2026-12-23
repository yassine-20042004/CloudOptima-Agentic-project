package com.cloudoptima.analytics.messaging.impl;

import com.cloudoptima.analytics.dto.AnomalyDetectedEvent;
import com.cloudoptima.analytics.messaging.AnalyticsKafkaProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyticsKafkaProducerImpl implements AnalyticsKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${cloudoptima.kafka.topics.anomalies-detected}")
    private String anomaliesDetectedTopic;

    @Value("${cloudoptima.kafka.producer-enabled:true}")
    private boolean producerEnabled;

    @Override
    public void publishAnomalyDetected(AnomalyDetectedEvent event) {
        if (!producerEnabled) {
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                kafkaTemplate.send(anomaliesDetectedTopic, event.getResourceId(), event)
                        .whenComplete((result, ex) -> {
                            if (ex != null) {
                                log.debug("Kafka unavailable while publishing anomaly [{}]: {}",
                                        event.getResourceId(), ex.getMessage());
                            } else {
                                log.info("Kafka anomaly event [{}] published to [{}] for resource [{}]",
                                        event.getAnomalyType(), anomaliesDetectedTopic, event.getResourceId());
                            }
                        });
            } catch (Exception ex) {
                log.debug("Kafka unavailable while publishing anomaly [{}]: {}",
                        event.getResourceId(), ex.getMessage());
            }
        });
    }
}
