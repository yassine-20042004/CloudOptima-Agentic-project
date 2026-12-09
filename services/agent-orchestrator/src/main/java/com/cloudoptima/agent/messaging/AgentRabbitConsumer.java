package com.cloudoptima.agent.messaging;

import com.cloudoptima.agent.dto.ChatOpsNotificationMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AgentRabbitConsumer {

    @RabbitListener(queues = "${cloudoptima.rabbitmq.queues.approval}")
    public void handleHumanApprovalDispatch(ChatOpsNotificationMessage message) {
        log.info("ChatOps HITL dispatch [{}]: Please approve action [{}] on [{}] (savings ${}/mo)",
                message.getCorrelationId(), message.getProposedAction(),
                message.getResourceId(), message.getEstimatedMonthlySavings());
    }

    @RabbitListener(queues = "${cloudoptima.rabbitmq.queues.notification}")
    public void handleChatOpsNotification(ChatOpsNotificationMessage message) {
        log.info("ChatOps Notification [{}] -> {}: {}",
                message.getChannel(), message.getTeam(), message.getMessage());
    }
}
