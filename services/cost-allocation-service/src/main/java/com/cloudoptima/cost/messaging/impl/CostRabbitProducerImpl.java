package com.cloudoptima.cost.messaging.impl;

import com.cloudoptima.cost.dto.CostRecalculationCommand;
import com.cloudoptima.cost.messaging.CostRabbitProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CostRabbitProducerImpl implements CostRabbitProducer {

    private final RabbitTemplate rabbitTemplate;

    @Value("${cloudoptima.rabbitmq.exchange}")
    private String commandsExchange;

    @Value("${cloudoptima.rabbitmq.routing-keys.recalculate}")
    private String recalculateRoutingKey;

    @Override
    public void enqueueRecalculation(CostRecalculationCommand command) {
        try {
            rabbitTemplate.convertAndSend(commandsExchange, recalculateRoutingKey, command);
            log.info("RabbitMQ recalculation command [{}] sent for team [{}]", command.getCommandId(), command.getTeam());
        } catch (Exception ex) {
            log.warn("RabbitMQ unavailable while sending recalculation command: {}", ex.getMessage());
        }
    }
}
