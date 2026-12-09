package com.cloudoptima.agent.messaging;

import com.cloudoptima.agent.dto.ChatOpsNotificationMessage;

/**
 * Interface de publication RabbitMQ pour les workflows d'approbation humaine et notifications ChatOps (Slack/Teams).
 */
public interface AgentRabbitProducer {

    void sendHumanApprovalRequest(ChatOpsNotificationMessage message);

    void sendChatOpsNotification(ChatOpsNotificationMessage message);
}
