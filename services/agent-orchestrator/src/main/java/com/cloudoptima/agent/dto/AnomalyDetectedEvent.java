package com.cloudoptima.agent.dto;

import java.time.Instant;

public class AnomalyDetectedEvent {
    private String correlationId;
    private String resourceId;
    private String provider;
    private String resourceType;
    private String team;
    private String environment;
    private String anomalyType;
    private Double anomalyScore;
    private Double actualCost;
    private Double expectedCost;
    private Double estimatedMonthlySavings;
    private String recommendedAction;
    private String severity;
    private Instant detectedAt;

    public AnomalyDetectedEvent() {}

    public static Builder builder() { return new Builder(); }

    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getResourceId() { return resourceId; }
    public void setResourceId(String resourceId) { this.resourceId = resourceId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public String getTeam() { return team; }
    public void setTeam(String team) { this.team = team; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public String getAnomalyType() { return anomalyType; }
    public void setAnomalyType(String anomalyType) { this.anomalyType = anomalyType; }
    public Double getAnomalyScore() { return anomalyScore; }
    public void setAnomalyScore(Double anomalyScore) { this.anomalyScore = anomalyScore; }
    public Double getActualCost() { return actualCost; }
    public void setActualCost(Double actualCost) { this.actualCost = actualCost; }
    public Double getExpectedCost() { return expectedCost; }
    public void setExpectedCost(Double expectedCost) { this.expectedCost = expectedCost; }
    public Double getEstimatedMonthlySavings() { return estimatedMonthlySavings; }
    public void setEstimatedMonthlySavings(Double estimatedMonthlySavings) { this.estimatedMonthlySavings = estimatedMonthlySavings; }
    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public Instant getDetectedAt() { return detectedAt; }
    public void setDetectedAt(Instant detectedAt) { this.detectedAt = detectedAt; }

    public static final class Builder {
        private final AnomalyDetectedEvent instance = new AnomalyDetectedEvent();

        public Builder correlationId(String correlationId) { instance.setCorrelationId(correlationId); return this; }
        public Builder resourceId(String resourceId) { instance.setResourceId(resourceId); return this; }
        public Builder provider(String provider) { instance.setProvider(provider); return this; }
        public Builder resourceType(String resourceType) { instance.setResourceType(resourceType); return this; }
        public Builder team(String team) { instance.setTeam(team); return this; }
        public Builder environment(String environment) { instance.setEnvironment(environment); return this; }
        public Builder anomalyType(String anomalyType) { instance.setAnomalyType(anomalyType); return this; }
        public Builder anomalyScore(Double anomalyScore) { instance.setAnomalyScore(anomalyScore); return this; }
        public Builder actualCost(Double actualCost) { instance.setActualCost(actualCost); return this; }
        public Builder expectedCost(Double expectedCost) { instance.setExpectedCost(expectedCost); return this; }
        public Builder estimatedMonthlySavings(Double estimatedMonthlySavings) { instance.setEstimatedMonthlySavings(estimatedMonthlySavings); return this; }
        public Builder recommendedAction(String recommendedAction) { instance.setRecommendedAction(recommendedAction); return this; }
        public Builder severity(String severity) { instance.setSeverity(severity); return this; }
        public Builder detectedAt(Instant detectedAt) { instance.setDetectedAt(detectedAt); return this; }
        public AnomalyDetectedEvent build() { return instance; }
    }
}
