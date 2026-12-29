package com.cloudoptima.agent.dto;

import com.cloudoptima.agent.model.ExecutionMode;
import jakarta.validation.constraints.NotBlank;

public class CostSituationRequest {
    @NotBlank
    private String resourceId;
    @NotBlank
    private String provider;
    private String resourceType;
    private String team;
    private String environment;
    private Double actualCost;
    private Double expectedCost;
    private Double estimatedMonthlySavings;
    private Double cpuUtilization;
    private String anomalyType;
    private String severity;
    @NotBlank
    private String recommendedAction;
    private String situationDescription;
    private ExecutionMode executionMode;

    public CostSituationRequest() {}

    public static Builder builder() { return new Builder(); }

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
    public Double getActualCost() { return actualCost; }
    public void setActualCost(Double actualCost) { this.actualCost = actualCost; }
    public Double getExpectedCost() { return expectedCost; }
    public void setExpectedCost(Double expectedCost) { this.expectedCost = expectedCost; }
    public Double getEstimatedMonthlySavings() { return estimatedMonthlySavings; }
    public void setEstimatedMonthlySavings(Double estimatedMonthlySavings) { this.estimatedMonthlySavings = estimatedMonthlySavings; }
    public Double getCpuUtilization() { return cpuUtilization; }
    public void setCpuUtilization(Double cpuUtilization) { this.cpuUtilization = cpuUtilization; }
    public String getAnomalyType() { return anomalyType; }
    public void setAnomalyType(String anomalyType) { this.anomalyType = anomalyType; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
    public String getSituationDescription() { return situationDescription; }
    public void setSituationDescription(String situationDescription) { this.situationDescription = situationDescription; }
    public ExecutionMode getExecutionMode() { return executionMode; }
    public void setExecutionMode(ExecutionMode executionMode) { this.executionMode = executionMode; }

    public static final class Builder {
        private final CostSituationRequest instance = new CostSituationRequest();

        public Builder resourceId(String resourceId) { instance.setResourceId(resourceId); return this; }
        public Builder provider(String provider) { instance.setProvider(provider); return this; }
        public Builder resourceType(String resourceType) { instance.setResourceType(resourceType); return this; }
        public Builder team(String team) { instance.setTeam(team); return this; }
        public Builder environment(String environment) { instance.setEnvironment(environment); return this; }
        public Builder actualCost(Double actualCost) { instance.setActualCost(actualCost); return this; }
        public Builder expectedCost(Double expectedCost) { instance.setExpectedCost(expectedCost); return this; }
        public Builder estimatedMonthlySavings(Double estimatedMonthlySavings) { instance.setEstimatedMonthlySavings(estimatedMonthlySavings); return this; }
        public Builder cpuUtilization(Double cpuUtilization) { instance.setCpuUtilization(cpuUtilization); return this; }
        public Builder anomalyType(String anomalyType) { instance.setAnomalyType(anomalyType); return this; }
        public Builder severity(String severity) { instance.setSeverity(severity); return this; }
        public Builder recommendedAction(String recommendedAction) { instance.setRecommendedAction(recommendedAction); return this; }
        public Builder situationDescription(String situationDescription) { instance.setSituationDescription(situationDescription); return this; }
        public Builder executionMode(ExecutionMode executionMode) { instance.setExecutionMode(executionMode); return this; }
        public CostSituationRequest build() { return instance; }
    }
}
