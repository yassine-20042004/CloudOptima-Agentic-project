package com.cloudoptima.agent.messaging.impl;

import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.messaging.AgentKafkaProducer;
import com.cloudoptima.agent.model.ImmutableAuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

@Component
public class AgentKafkaProducerImpl implements AgentKafkaProducer {

    private static final Logger log = LoggerFactory.getLogger(AgentKafkaProducerImpl.class);
    private static final long BROKER_RETRY_COOLDOWN_MS = 10_000L;

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final AtomicLong suppressUntilEpochMs = new AtomicLong(0L);

    @Value("${cloudoptima.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${cloudoptima.kafka.topics.telemetry-signals}")
    private String telemetrySignalsTopic;

    @Value("${cloudoptima.kafka.topics.proposals}")
    private String proposalsTopic;

    @Value("${cloudoptima.kafka.topics.decisions}")
    private String decisionsTopic;

    @Value("${cloudoptima.kafka.topics.audit-events}")
    private String auditEventsTopic;

    public AgentKafkaProducerImpl(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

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
        if (!kafkaEnabled || System.currentTimeMillis() < suppressUntilEpochMs.get()) {
            return;
        }
        try {
            kafkaTemplate.send(topic, key, payload);
            log.info("Kafka message published to [{}] key=[{}]", topic, key);
        } catch (Exception ex) {
            suppressUntilEpochMs.set(System.currentTimeMillis() + BROKER_RETRY_COOLDOWN_MS);
            log.warn("Kafka unavailable while publishing to [{}] (pausing Kafka retries for 10s): {}", topic, ex.getMessage());
        }
    }
}
