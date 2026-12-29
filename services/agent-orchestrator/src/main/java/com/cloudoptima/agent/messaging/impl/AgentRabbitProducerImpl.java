package com.cloudoptima.agent.messaging.impl;

import com.cloudoptima.agent.dto.ChatOpsNotificationMessage;
import com.cloudoptima.agent.messaging.AgentRabbitProducer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
public class AgentRabbitProducerImpl implements AgentRabbitProducer {

    private static final Logger log = LoggerFactory.getLogger(AgentRabbitProducerImpl.class);
    private static final long BROKER_RETRY_COOLDOWN_MS = 10_000L;

    private final RabbitTemplate rabbitTemplate;
    private final AtomicLong suppressUntilEpochMs = new AtomicLong(0L);

    @Value("${cloudoptima.rabbitmq.enabled:true}")
    private boolean rabbitEnabled;

    @Value("${cloudoptima.rabbitmq.exchange}")
    private String commandsExchange;

    @Value("${cloudoptima.rabbitmq.routing-keys.approval}")
    private String approvalRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.notification}")
    private String notificationRoutingKey;

    public AgentRabbitProducerImpl(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void sendHumanApprovalRequest(ChatOpsNotificationMessage message) {
        sendSafe(approvalRoutingKey, message);
    }

    @Override
    public void sendChatOpsNotification(ChatOpsNotificationMessage message) {
        sendSafe(notificationRoutingKey, message);
    }

    private void sendSafe(String routingKey, ChatOpsNotificationMessage message) {
        if (!rabbitEnabled || System.currentTimeMillis() < suppressUntilEpochMs.get()) {
            return;
        }
        try {
            rabbitTemplate.convertAndSend(commandsExchange, routingKey, message);
            log.info("RabbitMQ message published routingKey=[{}] correlationId=[{}]",
                    routingKey, message.getCorrelationId());
        } catch (Exception ex) {
            suppressUntilEpochMs.set(System.currentTimeMillis() + BROKER_RETRY_COOLDOWN_MS);
            log.warn("RabbitMQ unavailable while sending ChatOps/approval message (pausing retries for 10s): {}", ex.getMessage());
        }
    }
}
