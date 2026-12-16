package com.cloudoptima.agent.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "agent_decision_sessions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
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

    private Double estimatedMonthlySavings;
    private Double blastRadiusScore;
    private Integer dependencyCount;

    @Column(length = 1000)
    private String analysisReasoning;

    private String approvalToken;
    private String approvedBy;
    private String snapshotBackupId;
    private String simulationImpactSummary;
    private Instant createdAt;
    private Instant updatedAt;
}
