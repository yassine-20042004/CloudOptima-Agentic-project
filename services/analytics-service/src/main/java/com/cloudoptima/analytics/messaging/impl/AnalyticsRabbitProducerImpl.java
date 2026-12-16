package com.cloudoptima.analytics.messaging.impl;

import com.cloudoptima.analytics.dto.ForecastBatchCommand;
import com.cloudoptima.analytics.messaging.AnalyticsRabbitProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyticsRabbitProducerImpl implements AnalyticsRabbitProducer {

    private final RabbitTemplate rabbitTemplate;

    @Value("${cloudoptima.rabbitmq.exchange}")
    private String commandsExchange;

    @Value("${cloudoptima.rabbitmq.routing-keys.forecast}")
    private String forecastRoutingKey;

    @Override
    public void enqueueForecastBatch(ForecastBatchCommand command) {
        try {
            rabbitTemplate.convertAndSend(commandsExchange, forecastRoutingKey, command);
            log.info("RabbitMQ forecast batch [{}] queued for team [{}]", command.getBatchId(), command.getTeam());
        } catch (Exception ex) {
            log.warn("RabbitMQ unavailable while queueing forecast batch: {}", ex.getMessage());
        }
    }
}
