package com.cloudoptima.agent.messaging;

import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.model.ImmutableAuditLog;

/**
 * Interface de publication Kafka pour la communication inter-agents et l'audit immuable.
 */
public interface AgentKafkaProducer {

    void publishTelemetrySignal(AgentInterMessage message);

    void publishProposal(AgentInterMessage message);

    void publishDecision(AgentInterMessage message);

    void publishAuditEvent(ImmutableAuditLog auditLog);
}
