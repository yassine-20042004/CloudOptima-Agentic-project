package com.cloudoptima.agent.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "agent_decision_sessions")
public class AgentDecisionSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String correlationId;

    @Column(nullable = false)
    private String resourceId;

    private String provider;
    private String team;
    private String environment;
    private String proposedAction;

    @Enumerated(EnumType.STRING)
    private ExecutionMode executionMode;

    @Enumerated(EnumType.STRING)
    private DecisionStatus status;

    private Double actualCost;
    private Double estimatedMonthlySavings;
    private Double blastRadiusScore;
    private Integer dependencyCount;

    @Column(length = 1000)
    private String costSituationSummary;

    @Column(length = 1000)
    private String analysisReasoning;

    private String committeeConsensus;
    private Integer votesFor;
    private Integer votesAgainst;

    @Column(length = 1500)
    private String discussionSummary;

    private String approvalToken;
    private String approvedBy;
    private String snapshotBackupId;
    private String simulationImpactSummary;
    private Instant createdAt;
    private Instant updatedAt;

    public AgentDecisionSession() {}

    public static Builder builder() {
        return new Builder();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getResourceId() { return resourceId; }
    public void setResourceId(String resourceId) { this.resourceId = resourceId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getTeam() { return team; }
    public void setTeam(String team) { this.team = team; }
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    public String getProposedAction() { return proposedAction; }
    public void setProposedAction(String proposedAction) { this.proposedAction = proposedAction; }
    public ExecutionMode getExecutionMode() { return executionMode; }
    public void setExecutionMode(ExecutionMode executionMode) { this.executionMode = executionMode; }
    public DecisionStatus getStatus() { return status; }
    public void setStatus(DecisionStatus status) { this.status = status; }
    public Double getActualCost() { return actualCost; }
    public void setActualCost(Double actualCost) { this.actualCost = actualCost; }
    public Double getEstimatedMonthlySavings() { return estimatedMonthlySavings; }
    public void setEstimatedMonthlySavings(Double estimatedMonthlySavings) { this.estimatedMonthlySavings = estimatedMonthlySavings; }
    public Double getBlastRadiusScore() { return blastRadiusScore; }
    public void setBlastRadiusScore(Double blastRadiusScore) { this.blastRadiusScore = blastRadiusScore; }
    public Integer getDependencyCount() { return dependencyCount; }
    public void setDependencyCount(Integer dependencyCount) { this.dependencyCount = dependencyCount; }
    public String getCostSituationSummary() { return costSituationSummary; }
    public void setCostSituationSummary(String costSituationSummary) { this.costSituationSummary = costSituationSummary; }
    public String getAnalysisReasoning() { return analysisReasoning; }
    public void setAnalysisReasoning(String analysisReasoning) { this.analysisReasoning = analysisReasoning; }
    public String getCommitteeConsensus() { return committeeConsensus; }
    public void setCommitteeConsensus(String committeeConsensus) { this.committeeConsensus = committeeConsensus; }
    public Integer getVotesFor() { return votesFor; }
    public void setVotesFor(Integer votesFor) { this.votesFor = votesFor; }
    public Integer getVotesAgainst() { return votesAgainst; }
    public void setVotesAgainst(Integer votesAgainst) { this.votesAgainst = votesAgainst; }
    public String getDiscussionSummary() { return discussionSummary; }
    public void setDiscussionSummary(String discussionSummary) { this.discussionSummary = discussionSummary; }
    public String getApprovalToken() { return approvalToken; }
    public void setApprovalToken(String approvalToken) { this.approvalToken = approvalToken; }
    public String getApprovedBy() { return approvedBy; }
    public void setApprovedBy(String approvedBy) { this.approvedBy = approvedBy; }
    public String getSnapshotBackupId() { return snapshotBackupId; }
    public void setSnapshotBackupId(String snapshotBackupId) { this.snapshotBackupId = snapshotBackupId; }
    public String getSimulationImpactSummary() { return simulationImpactSummary; }
    public void setSimulationImpactSummary(String simulationImpactSummary) { this.simulationImpactSummary = simulationImpactSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public static final class Builder {
        private final AgentDecisionSession instance = new AgentDecisionSession();

        public Builder id(Long id) { instance.setId(id); return this; }
        public Builder correlationId(String correlationId) { instance.setCorrelationId(correlationId); return this; }
        public Builder resourceId(String resourceId) { instance.setResourceId(resourceId); return this; }
        public Builder provider(String provider) { instance.setProvider(provider); return this; }
        public Builder team(String team) { instance.setTeam(team); return this; }
        public Builder environment(String environment) { instance.setEnvironment(environment); return this; }
        public Builder proposedAction(String proposedAction) { instance.setProposedAction(proposedAction); return this; }
        public Builder executionMode(ExecutionMode executionMode) { instance.setExecutionMode(executionMode); return this; }
        public Builder status(DecisionStatus status) { instance.setStatus(status); return this; }
        public Builder actualCost(Double actualCost) { instance.setActualCost(actualCost); return this; }
        public Builder estimatedMonthlySavings(Double estimatedMonthlySavings) { instance.setEstimatedMonthlySavings(estimatedMonthlySavings); return this; }
        public Builder blastRadiusScore(Double blastRadiusScore) { instance.setBlastRadiusScore(blastRadiusScore); return this; }
        public Builder dependencyCount(Integer dependencyCount) { instance.setDependencyCount(dependencyCount); return this; }
        public Builder costSituationSummary(String costSituationSummary) { instance.setCostSituationSummary(costSituationSummary); return this; }
        public Builder analysisReasoning(String analysisReasoning) { instance.setAnalysisReasoning(analysisReasoning); return this; }
        public Builder committeeConsensus(String committeeConsensus) { instance.setCommitteeConsensus(committeeConsensus); return this; }
        public Builder votesFor(Integer votesFor) { instance.setVotesFor(votesFor); return this; }
        public Builder votesAgainst(Integer votesAgainst) { instance.setVotesAgainst(votesAgainst); return this; }
        public Builder discussionSummary(String discussionSummary) { instance.setDiscussionSummary(discussionSummary); return this; }
        public Builder approvalToken(String approvalToken) { instance.setApprovalToken(approvalToken); return this; }
        public Builder approvedBy(String approvedBy) { instance.setApprovedBy(approvedBy); return this; }
        public Builder snapshotBackupId(String snapshotBackupId) { instance.setSnapshotBackupId(snapshotBackupId); return this; }
        public Builder simulationImpactSummary(String simulationImpactSummary) { instance.setSimulationImpactSummary(simulationImpactSummary); return this; }
        public Builder createdAt(Instant createdAt) { instance.setCreatedAt(createdAt); return this; }
        public Builder updatedAt(Instant updatedAt) { instance.setUpdatedAt(updatedAt); return this; }
        public AgentDecisionSession build() { return instance; }
    }
}
