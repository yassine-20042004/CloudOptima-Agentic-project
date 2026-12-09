package com.cloudoptima.agent.messaging.impl;

import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.messaging.AgentKafkaProducer;
import com.cloudoptima.agent.model.ImmutableAuditLog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AgentKafkaProducerImpl implements AgentKafkaProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${cloudoptima.kafka.topics.telemetry-signals}")
    private String telemetrySignalsTopic;

    @Value("${cloudoptima.kafka.topics.proposals}")
    private String proposalsTopic;

    @Value("${cloudoptima.kafka.topics.decisions}")
    private String decisionsTopic;

    @Value("${cloudoptima.kafka.topics.audit-events}")
    private String auditEventsTopic;

    @Override
    public void publishTelemetrySignal(AgentInterMessage message) {
        sendSafe(telemetrySignalsTopic, message.getCorrelationId(), message);
    }

    @Override
    public void publishProposal(AgentInterMessage message) {
        sendSafe(proposalsTopic, message.getCorrelationId(), message);
    }

    @Override
    public void publishDecision(AgentInterMessage message) {
        sendSafe(decisionsTopic, message.getCorrelationId(), message);
    }

    @Override
    public void publishAuditEvent(ImmutableAuditLog auditLog) {
        sendSafe(auditEventsTopic, auditLog.getCorrelationId(), auditLog);
    }

    private void sendSafe(String topic, String key, Object payload) {
        try {
            kafkaTemplate.send(topic, key, payload);
            log.info("Kafka message published to [{}] key=[{}]", topic, key);
        } catch (Exception ex) {
            log.warn("Kafka unavailable while publishing to [{}]: {}", topic, ex.getMessage());
        }
    }
}
