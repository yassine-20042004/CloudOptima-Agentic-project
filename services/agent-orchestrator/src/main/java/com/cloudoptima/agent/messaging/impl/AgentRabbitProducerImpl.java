package com.cloudoptima.agent.messaging.impl;

import com.cloudoptima.agent.dto.ChatOpsNotificationMessage;
import com.cloudoptima.agent.messaging.AgentRabbitProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AgentRabbitProducerImpl implements AgentRabbitProducer {

    private final RabbitTemplate rabbitTemplate;

    @Value("${cloudoptima.rabbitmq.exchange}")
    private String commandsExchange;

    @Value("${cloudoptima.rabbitmq.routing-keys.approval}")
    private String approvalRoutingKey;

    @Value("${cloudoptima.rabbitmq.routing-keys.notification}")
    private String notificationRoutingKey;

    @Override
    public void sendHumanApprovalRequest(ChatOpsNotificationMessage message) {
        sendSafe(approvalRoutingKey, message);
    }

    @Override
    public void sendChatOpsNotification(ChatOpsNotificationMessage message) {
        sendSafe(notificationRoutingKey, message);
    }

    private void sendSafe(String routingKey, ChatOpsNotificationMessage message) {
        try {
            rabbitTemplate.convertAndSend(commandsExchange, routingKey, message);
            log.info("RabbitMQ message published routingKey=[{}] correlationId=[{}]",
                    routingKey, message.getCorrelationId());
        } catch (Exception ex) {
            log.warn("RabbitMQ unavailable while sending ChatOps/approval message: {}", ex.getMessage());
        }
    }
}
