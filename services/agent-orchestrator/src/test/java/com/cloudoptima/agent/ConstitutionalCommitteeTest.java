package com.cloudoptima.agent;

import com.cloudoptima.agent.agent.impl.AnalysisAgentImpl;
import com.cloudoptima.agent.agent.impl.ExecutionAgentImpl;
import com.cloudoptima.agent.agent.impl.TelemetryAgentImpl;
import com.cloudoptima.agent.consensus.impl.ConstitutionalConsensusEngineImpl;
import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.exception.ConstitutionalSecurityException;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.DecisionStatus;
import com.cloudoptima.agent.model.ExecutionMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConstitutionalCommitteeTest {

    @Test
    void executionAgentMustBlockUnapprovedSupervisedActionAndSucceedAfterHumanApproval() {
        ConstitutionalConsensusEngineImpl consensus = new ConstitutionalConsensusEngineImpl("TestSecret2026");
        TelemetryAgentImpl telemetryAgent = new TelemetryAgentImpl();
        AnalysisAgentImpl analysisAgent = new AnalysisAgentImpl(consensus);
        ExecutionAgentImpl executionAgent = new ExecutionAgentImpl(consensus);

        AnomalyDetectedEvent anomaly = AnomalyDetectedEvent.builder()
                .correlationId("corr-001")
                .resourceId("vol-orphan-123")
                .provider("AWS")
                .team("data-platform")
                .environment("dev")
                .recommendedAction("TERMINATE_ORPHAN")
                .estimatedMonthlySavings(89.50)
                .build();

        AgentInterMessage signal = telemetryAgent.scanAndEmitSignal(anomaly);
        AgentDecisionSession session = analysisAgent.evaluateImpactAndSign(signal, ExecutionMode.SUPERVISED);

        assertEquals(DecisionStatus.AWAITING_HUMAN_APPROVAL, session.getStatus());
        assertNotNull(session.getApprovalToken());

        assertThrows(ConstitutionalSecurityException.class, () -> executionAgent.executeWithSafeguard(session));

        session.setStatus(DecisionStatus.APPROVED);
        session.setApprovedBy("yassine.janane");

        AgentDecisionSession executed = executionAgent.executeWithSafeguard(session);
        assertEquals(DecisionStatus.EXECUTED, executed.getStatus());
        assertNotNull(executed.getSnapshotBackupId());
    }
}
