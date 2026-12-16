package com.cloudoptima.agent.agent.impl;

import com.cloudoptima.agent.agent.TelemetryAgent;
import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.model.AgentRole;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class TelemetryAgentImpl implements TelemetryAgent {

    @Override
    public AgentRole getRole() {
        return AgentRole.TELEMETRY_AGENT;
    }

    @Override
    public String getMandate() {
        return "READ_ONLY_INFRASTRUCTURE_SCANNER";
    }

    @Override
    public AgentInterMessage scanAndEmitSignal(AnomalyDetectedEvent anomaly) {
        String correlationId = anomaly.getCorrelationId() != null
                ? anomaly.getCorrelationId()
                : UUID.randomUUID().toString();

        Map<String, Object> evidence = new HashMap<>();
        evidence.put("resourceId", anomaly.getResourceId());
        evidence.put("provider", anomaly.getProvider());
        evidence.put("resourceType", anomaly.getResourceType() != null ? anomaly.getResourceType() : "COMPUTE_VM");
        evidence.put("team", anomaly.getTeam() != null ? anomaly.getTeam() : "shared-platform");
        evidence.put("environment", anomaly.getEnvironment() != null ? anomaly.getEnvironment() : "unknown");
        evidence.put("anomalyType", anomaly.getAnomalyType() != null ? anomaly.getAnomalyType() : "COST_SPIKE");
        evidence.put("anomalyScore", anomaly.getAnomalyScore() != null ? anomaly.getAnomalyScore() : 0.90);
        evidence.put("actualCost", anomaly.getActualCost() != null ? anomaly.getActualCost() : 0.0);
        evidence.put("estimatedMonthlySavings", anomaly.getEstimatedMonthlySavings() != null ? anomaly.getEstimatedMonthlySavings() : 0.0);
        evidence.put("severity", anomaly.getSeverity() != null ? anomaly.getSeverity() : "HIGH");

        String proposal = anomaly.getRecommendedAction() != null ? anomaly.getRecommendedAction() : "DOWNSIZE";

        return AgentInterMessage.builder()
                .correlationId(correlationId)
                .senderAgent(AgentRole.TELEMETRY_AGENT)
                .timestamp(Instant.now())
                .proposal(proposal)
                .evidence(evidence)
                .build();
    }
}
