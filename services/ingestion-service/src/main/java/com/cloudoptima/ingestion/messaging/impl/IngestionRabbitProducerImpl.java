package com.cloudoptima.ingestion.messaging.impl;

import com.cloudoptima.ingestion.dto.IngestionJobCommand;
import com.cloudoptima.ingestion.messaging.IngestionRabbitProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionRabbitProducerImpl implements IngestionRabbitProducer {

    private final RabbitTemplate rabbitTemplate;

    @Value("${cloudoptima.rabbitmq.exchange}")
    private String commandsExchange;

    @Value("${cloudoptima.rabbitmq.routing-keys.collect}")
    private String collectRoutingKey;

    @Override
    public void enqueueCollectionJob(IngestionJobCommand command) {
        try {
            rabbitTemplate.convertAndSend(commandsExchange, collectRoutingKey, command);
            log.info("RabbitMQ collection job [{}] enqueued for provider [{}]", command.getJobId(), command.getProvider());
        } catch (Exception ex) {
            log.warn("RabbitMQ broker unavailable while enqueuing job [{}]: {}", command.getJobId(), ex.getMessage());
        }
    }
}
