package com.cloudoptima.agent.messaging;

import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.service.AgentOrchestratorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class AgentKafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(AgentKafkaConsumer.class);

    private final AgentOrchestratorService orchestratorService;

    public AgentKafkaConsumer(AgentOrchestratorService orchestratorService) {
        this.orchestratorService = orchestratorService;
    }

    @KafkaListener(topics = "${cloudoptima.kafka.topics.anomalies-detected}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeAnomaly(AnomalyDetectedEvent anomaly) {
        log.info("Kafka anomaly received by Agentic Committee: resource=[{}] severity=[{}]",
                anomaly.getResourceId(), anomaly.getSeverity());
        orchestratorService.handleAnomaly(anomaly, false);
    }
}
