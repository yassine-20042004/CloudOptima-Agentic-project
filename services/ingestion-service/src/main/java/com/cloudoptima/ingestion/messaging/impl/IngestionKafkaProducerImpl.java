package com.cloudoptima.ingestion.messaging.impl;

import com.cloudoptima.ingestion.dto.IngestionStatusEvent;
import com.cloudoptima.ingestion.dto.NormalizedCostEvent;
import com.cloudoptima.ingestion.messaging.IngestionKafkaProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionKafkaProducerImpl implements IngestionKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${cloudoptima.kafka.topics.billing-normalized}")
    private String billingNormalizedTopic;

    @Value("${cloudoptima.kafka.topics.billing-updated:cloudoptima.billing.updated}")
    private String billingUpdatedTopic;

    @Value("${cloudoptima.kafka.topics.ingestion-status:cloudoptima.ingestion.status}")
    private String ingestionStatusTopic;

    @Override
    public void publishNormalizedCostEvent(NormalizedCostEvent event) {
        try {
            CompletableFuture<?> future = kafkaTemplate.send(billingNormalizedTopic, event.getExternalResourceId(), event);
            if (future != null) {
                future.whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.warn("Kafka broker unavailable while publishing to [{}] for resource [{}]: {}",
                                billingNormalizedTopic, event.getExternalResourceId(), ex.getMessage());
                    } else {
                        log.info("Kafka event published to [{}] for resource [{}]",
                                billingNormalizedTopic, event.getExternalResourceId());
                    }
                });
            }
        } catch (Exception ex) {
            log.warn("Kafka broker unavailable during publish for resource [{}]: {}",
                    event.getExternalResourceId(), ex.getMessage());
        }
    }

    @Override
    public void publishUpdatedCostEvent(NormalizedCostEvent event) {
        try {
            CompletableFuture<?> future = kafkaTemplate.send(billingUpdatedTopic, event.getExternalResourceId(), event);
            if (future != null) {
                future.whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.warn("Kafka broker unavailable while publishing cost update to [{}] for resource [{}]: {}",
                                billingUpdatedTopic, event.getExternalResourceId(), ex.getMessage());
                    } else {
                        log.info("Kafka cost update published to [{}] for resource [{}] (idempotencyKey=[{}], billingAmount=[{}])",
                                billingUpdatedTopic, event.getExternalResourceId(), event.getIdempotencyKey(), event.getBillingAmount());
                    }
                });
            }
        } catch (Exception ex) {
            log.warn("Kafka broker unavailable during cost update publish for resource [{}]: {}",
                    event.getExternalResourceId(), ex.getMessage());
        }
    }

    @Override
    public void publishIngestionStatus(IngestionStatusEvent event) {
        try {
            String key = (event.getProvider() != null ? event.getProvider() : "UNKNOWN")
                    + ":" + (event.getAccountId() != null ? event.getAccountId() : "default");
            CompletableFuture<?> future = kafkaTemplate.send(ingestionStatusTopic, key, event);
            if (future != null) {
                future.whenComplete((res, ex) -> {
                    if (ex != null) {
                        log.warn("Kafka broker unavailable while publishing ingestion status to [{}]: {}",
                                ingestionStatusTopic, ex.getMessage());
                    } else {
                        log.info("Kafka ingestion status published to [{}]: provider=[{}] status=[{}] count=[{}]",
                                ingestionStatusTopic, event.getProvider(), event.getStatus(), event.getResourceCount());
                    }
                });
            }
        } catch (Exception ex) {
            log.warn("Kafka broker unavailable during status publish to [{}]: {}",
                    ingestionStatusTopic, ex.getMessage());
        }
    }
}
