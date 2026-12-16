package com.cloudoptima.agent.messaging;

import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.service.AgentOrchestratorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AgentKafkaConsumer {

    private final AgentOrchestratorService orchestratorService;

    @KafkaListener(topics = "${cloudoptima.kafka.topics.anomalies-detected}", groupId = "${spring.kafka.consumer.group-id}")
    public void consumeAnomaly(AnomalyDetectedEvent anomaly) {
        log.info("Kafka anomaly received by Agentic Committee: resource=[{}] severity=[{}]",
                anomaly.getResourceId(), anomaly.getSeverity());
        orchestratorService.handleAnomaly(anomaly, false);
    }
}
