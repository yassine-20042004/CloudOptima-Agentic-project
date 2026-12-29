package com.cloudoptima.agent;

import com.cloudoptima.agent.agent.impl.AnalysisAgentImpl;
import com.cloudoptima.agent.agent.impl.ExecutionAgentImpl;
import com.cloudoptima.agent.agent.impl.TelemetryAgentImpl;
import com.cloudoptima.agent.committee.impl.FinOpsCommitteeDeliberationEngineImpl;
import com.cloudoptima.agent.consensus.impl.ConstitutionalConsensusEngineImpl;
import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.exception.ConstitutionalSecurityException;
import com.cloudoptima.agent.model.*;
import com.cloudoptima.agent.policy.impl.YamlPolicyEvaluatorImpl;
import org.junit.jupiter.api.Test;

import java.util.List;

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

    @Test
    void committeeDeliberationShouldProduceFourRoundsAndRespectPolicyVeto() {
        ConstitutionalConsensusEngineImpl consensus = new ConstitutionalConsensusEngineImpl("TestSecret2026");
        TelemetryAgentImpl telemetryAgent = new TelemetryAgentImpl();
        AnalysisAgentImpl analysisAgent = new AnalysisAgentImpl(consensus);
        YamlPolicyEvaluatorImpl policyEvaluator = new YamlPolicyEvaluatorImpl();
        FinOpsCommitteeDeliberationEngineImpl deliberationEngine = new FinOpsCommitteeDeliberationEngineImpl();

        AnomalyDetectedEvent prodEvent = AnomalyDetectedEvent.builder()
                .correlationId("corr-prod-002")
                .resourceId("db-prod-main")
                .provider("AWS")
                .resourceType("DATABASE")
                .team("checkout")
                .environment("prod")
                .actualCost(2400.0)
                .expectedCost(1000.0)
                .estimatedMonthlySavings(900.0)
                .recommendedAction("TERMINATE_ORPHAN")
                .severity("CRITICAL")
                .build();

        FinOpsPolicy prodGuard = FinOpsPolicy.builder()
                .policyName("prod-no-destructive")
                .scopeEnvironment("prod")
                .scopeTeam("*")
                .maxBlastRadius(80.0)
                .requireHumanApproval(true)
                .yamlRule("allowDestructive: false\nrequireHumanApproval: true")
                .active(true)
                .build();

        FinOpsPolicy malformedPolicy = FinOpsPolicy.builder()
                .policyName("malformed-yaml-safe")
                .scopeEnvironment("dev")
                .scopeTeam("*")
                .maxBlastRadius(95.0)
                .yamlRule("broken: [unclosed")
                .active(true)
                .build();

        AgentInterMessage signal = telemetryAgent.scanAndEmitSignal(prodEvent);
        AgentDecisionSession session = analysisAgent.evaluateImpactAndSign(signal, ExecutionMode.SUPERVISED);

        boolean allowed = policyEvaluator.isProposalAllowed(session, List.of(prodGuard, malformedPolicy));
        assertFalse(allowed);

        // Malformed YAML alone must not crash policy evaluation
        assertDoesNotThrow(() -> policyEvaluator.isProposalAllowed(session, List.of(malformedPolicy)));

        List<CommitteeDiscussionMessage> messages = deliberationEngine.deliberate(
                prodEvent, signal, session, List.of(prodGuard), allowed, true
        );

        assertEquals(4, messages.size());
        assertEquals("TELEMETRY_AGENT", messages.get(0).getSpeakerAgent());
        assertEquals("ANALYSIS_AGENT", messages.get(1).getSpeakerAgent());
        assertEquals("POLICY_GOVERNANCE_AGENT", messages.get(2).getSpeakerAgent());
        assertEquals(VoteType.REJECT, messages.get(2).getStance());
        assertEquals("EXECUTION_AGENT", messages.get(3).getSpeakerAgent());
        assertEquals("VETOED_BY_POLICY", session.getCommitteeConsensus());
    }
}
