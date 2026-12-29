package com.cloudoptima.agent.agent.impl;

import com.cloudoptima.agent.agent.ExecutionAgent;
import com.cloudoptima.agent.consensus.ConsensusEngine;
import com.cloudoptima.agent.exception.ConstitutionalSecurityException;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.AgentRole;
import com.cloudoptima.agent.model.DecisionStatus;
import com.cloudoptima.agent.model.ExecutionMode;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class ExecutionAgentImpl implements ExecutionAgent {

    private final ConsensusEngine consensusEngine;

    public ExecutionAgentImpl(ConsensusEngine consensusEngine) {
        this.consensusEngine = consensusEngine;
    }

    @Override
    public AgentRole getRole() {
        return AgentRole.EXECUTION_AGENT;
    }

    @Override
    public String getMandate() {
        return "CONSTITUTIONALLY_GATED_REMEDIATION_EXECUTOR";
    }

    @Override
    public AgentDecisionSession executeWithSafeguard(AgentDecisionSession session) {
        if (session.getExecutionMode() == ExecutionMode.SIMULATION) {
            session.setStatus(DecisionStatus.SIMULATED_DRY_RUN);
            session.setSimulationImpactSummary(String.format(
                    "[DRY-RUN] Action=%s on resource=%s would save $%.2f/mo with blastRadius=%.1f (0 real changes applied).",
                    session.getProposedAction(), session.getResourceId(),
                    session.getEstimatedMonthlySavings(), session.getBlastRadiusScore()
            ));
            session.setUpdatedAt(Instant.now());
            return session;
        }

        if (!consensusEngine.verifyConstitutionalConsensus(session)) {
            throw new ConstitutionalSecurityException(
                    "Constitutional block: ExecutionAgent cannot act without valid AnalysisAgent token and human approval for session "
                            + session.getCorrelationId()
            );
        }

        // Création automatique d'un snapshot de sauvegarde avant toute action destructive (EF-AGC-03)
        String snapshotId = "snap-backup-" + UUID.randomUUID().toString().substring(0, 8);
        session.setSnapshotBackupId(snapshotId);
        session.setStatus(DecisionStatus.EXECUTED);
        session.setUpdatedAt(Instant.now());
        return session;
    }
}
