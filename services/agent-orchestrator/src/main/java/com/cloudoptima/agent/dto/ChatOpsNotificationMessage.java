package com.cloudoptima.agent.dto;

public class ChatOpsNotificationMessage {
    private String correlationId;
    private String channel;
    private String team;
    private String resourceId;
    private String proposedAction;
    private Double estimatedMonthlySavings;
    private String status;
    private String message;

    public ChatOpsNotificationMessage() {}

    public static Builder builder() { return new Builder(); }

    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getTeam() { return team; }
    public void setTeam(String team) { this.team = team; }
    public String getResourceId() { return resourceId; }
    public void setResourceId(String resourceId) { this.resourceId = resourceId; }
    public String getProposedAction() { return proposedAction; }
    public void setProposedAction(String proposedAction) { this.proposedAction = proposedAction; }
    public Double getEstimatedMonthlySavings() { return estimatedMonthlySavings; }
    public void setEstimatedMonthlySavings(Double estimatedMonthlySavings) { this.estimatedMonthlySavings = estimatedMonthlySavings; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public static final class Builder {
        private final ChatOpsNotificationMessage instance = new ChatOpsNotificationMessage();

        public Builder correlationId(String correlationId) { instance.setCorrelationId(correlationId); return this; }
        public Builder channel(String channel) { instance.setChannel(channel); return this; }
        public Builder team(String team) { instance.setTeam(team); return this; }
        public Builder resourceId(String resourceId) { instance.setResourceId(resourceId); return this; }
        public Builder proposedAction(String proposedAction) { instance.setProposedAction(proposedAction); return this; }
        public Builder estimatedMonthlySavings(Double estimatedMonthlySavings) { instance.setEstimatedMonthlySavings(estimatedMonthlySavings); return this; }
        public Builder status(String status) { instance.setStatus(status); return this; }
        public Builder message(String message) { instance.setMessage(message); return this; }
        public ChatOpsNotificationMessage build() { return instance; }
    }
}
