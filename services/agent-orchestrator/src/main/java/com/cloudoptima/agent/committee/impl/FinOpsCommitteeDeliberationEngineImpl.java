package com.cloudoptima.agent.committee.impl;

import com.cloudoptima.agent.committee.CommitteeDeliberationEngine;
import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.gemini.GeminiCommitteeOrchestratorClient;
import com.cloudoptima.agent.model.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class FinOpsCommitteeDeliberationEngineImpl implements CommitteeDeliberationEngine {

    private final GeminiCommitteeOrchestratorClient geminiClient;

    public FinOpsCommitteeDeliberationEngineImpl() {
        this.geminiClient = null;
    }

    @Autowired
    public FinOpsCommitteeDeliberationEngineImpl(GeminiCommitteeOrchestratorClient geminiClient) {
        this.geminiClient = geminiClient;
    }

    @Override
    public List<CommitteeDiscussionMessage> deliberate(
            AnomalyDetectedEvent costSituation,
            AgentInterMessage telemetrySignal,
            AgentDecisionSession session,
            List<FinOpsPolicy> activePolicies,
            boolean policyAllowed,
            boolean humanApprovalRequired) {

        double blastRadius = session.getBlastRadiusScore() != null ? session.getBlastRadiusScore() : 0.0;

        // Try Gemini AI Orchestrator first when configured; fall back transparently if unavailable
        if (geminiClient != null && geminiClient.isReady()) {
            Optional<GeminiCommitteeOrchestratorClient.GeminiDeliberationResult> aiResult =
                    geminiClient.orchestrateDeliberation(
                            costSituation, session, activePolicies, policyAllowed, humanApprovalRequired
                    );
            if (aiResult.isPresent()) {
                GeminiCommitteeOrchestratorClient.GeminiDeliberationResult res = aiResult.get();
                List<CommitteeDiscussionMessage> transcript = res.messages();
                int votesFor = (int) transcript.stream()
                        .filter(m -> m.getStance() == VoteType.APPROVE || m.getStance() == VoteType.APPROVE_WITH_CONDITIONS)
                        .count();
                int votesAgainst = (int) transcript.stream()
                        .filter(m -> m.getStance() == VoteType.REJECT)
                        .count();

                session.setVotesFor(votesFor);
                session.setVotesAgainst(votesAgainst);
                session.setCommitteeConsensus(resolveConsensusLabel(
                        policyAllowed, session.getExecutionMode(), humanApprovalRequired, blastRadius, votesFor, transcript.size()
                ));
                String aiSummary = res.executiveSummary() != null && !res.executiveSummary().isBlank()
                        ? String.format("[Gemini AI · %s] %s", res.modelUsed(), res.executiveSummary())
                        : String.format("[Gemini AI · %s] %s", res.modelUsed(), buildDiscussionSummary(session, transcript));
                session.setDiscussionSummary(aiSummary);
                return transcript;
            }
        }

        List<CommitteeDiscussionMessage> transcript = new ArrayList<>();
        String corrId = session.getCorrelationId();
        double actualCost = costSituation.getActualCost() != null ? costSituation.getActualCost() : 0.0;
        double expectedCost = costSituation.getExpectedCost() != null ? costSituation.getExpectedCost() : 0.0;
        double savings = session.getEstimatedMonthlySavings() != null ? session.getEstimatedMonthlySavings() : 0.0;
        String env = session.getEnvironment() != null ? session.getEnvironment() : "unknown";
        String severity = costSituation.getSeverity() != null ? costSituation.getSeverity() : "MEDIUM";

        // Round 1: TelemetryAgent presents the cost situation and evidence
        VoteType telemetryVote = savings > 0 ? VoteType.APPROVE : VoteType.CONCERN;
        String telemetryArg = String.format(Locale.ROOT,
                "Cost situation detected on %s (%s, team=%s, env=%s). Anomaly=%s [severity=%s]. " +
                "Current spend=$%.2f/mo vs baseline=$%.2f/mo. Proposed action '%s' unlocks ~$%.2f/mo in savings.",
                session.getResourceId(),
                session.getProvider(),
                session.getTeam(),
                env,
                costSituation.getAnomalyType() != null ? costSituation.getAnomalyType() : "COST_OPTIMIZATION",
                severity,
                actualCost,
                expectedCost,
                session.getProposedAction(),
                savings
        );
        transcript.add(CommitteeDiscussionMessage.builder()
                .correlationId(corrId)
                .roundNumber(1)
                .speakerAgent(AgentRole.TELEMETRY_AGENT.name())
                .speakerTitle("Cost & Telemetry Scout (Read-Only)")
                .stance(telemetryVote)
                .argument(telemetryArg)
                .proposedCondition("Verify latest 15m utilization metrics before applying change")
                .confidenceScore(0.94)
                .timestamp(Instant.now())
                .build());

        // Round 2: AnalysisAgent evaluates blast radius, dependencies & operational risk
        boolean highBlast = blastRadius >= 55.0 || "prod".equalsIgnoreCase(env);
        VoteType analysisVote = highBlast ? VoteType.APPROVE_WITH_CONDITIONS : VoteType.APPROVE;
        String analysisArg = String.format(Locale.ROOT,
                "Technical impact review: %s Risk assessment yields blastRadius=%.1f/100 across %d downstream dependencies in '%s'. %s",
                session.getAnalysisReasoning(),
                blastRadius,
                session.getDependencyCount() != null ? session.getDependencyCount() : 0,
                env,
                highBlast
                        ? "Production/high-impact boundary detected: recommending mandatory snapshot + human sign-off."
                        : "Low operational risk: safe for controlled remediation with automatic backup."
        );
        transcript.add(CommitteeDiscussionMessage.builder()
                .correlationId(corrId)
                .roundNumber(2)
                .speakerAgent(AgentRole.ANALYSIS_AGENT.name())
                .speakerTitle("Impact & Dependency Analyst")
                .stance(analysisVote)
                .argument(analysisArg)
                .proposedCondition(highBlast
                        ? "Require Human-in-the-Loop approval + pre-action snapshot"
                        : "Automatic pre-action snapshot backup")
                .confidenceScore(highBlast ? 0.86 : 0.93)
                .timestamp(Instant.now())
                .build());

        // Round 3: Policy & Constitutional Governance review
        int policyCount = activePolicies != null ? (int) activePolicies.stream().filter(p -> Boolean.TRUE.equals(p.getActive())).count() : 0;
        VoteType policyVote;
        String policyArg;
        String policyCond;

        if (!policyAllowed) {
            policyVote = VoteType.REJECT;
            policyArg = String.format(Locale.ROOT,
                    "Constitutional Policy VETO across %d active YAML rule(s): action '%s' in env='%s' (blastRadius=%.1f) breaches active FinOps guardrails.",
                    policyCount, session.getProposedAction(), env, blastRadius
            );
            policyCond = "Action blocked; relax policy or switch to non-destructive rightsizing";
        } else if (humanApprovalRequired || session.getExecutionMode() == ExecutionMode.SUPERVISED) {
            policyVote = VoteType.APPROVE_WITH_CONDITIONS;
            policyArg = String.format(
                    "Evaluated %d active YAML policy rule(s): proposal is compliant provided Human-in-the-Loop authorization is recorded before execution.",
                    policyCount
            );
            policyCond = "Human approval token required before ExecutionAgent unlocks";
        } else {
            policyVote = VoteType.APPROVE;
            policyArg = String.format(
                    "Evaluated %d active YAML policy rule(s): all constitutional guardrails satisfied for autonomous low-risk execution.",
                    policyCount
            );
            policyCond = "Immutable SHA-256 audit log entry required";
        }
        transcript.add(CommitteeDiscussionMessage.builder()
                .correlationId(corrId)
                .roundNumber(3)
                .speakerAgent("POLICY_GOVERNANCE_AGENT")
                .speakerTitle("Constitutional Policy Guardian")
                .stance(policyVote)
                .argument(policyArg)
                .proposedCondition(policyCond)
                .confidenceScore(0.98)
                .timestamp(Instant.now())
                .build());

        // Round 4: ExecutionAgent readiness & committee verdict synthesis
        VoteType execVote;
        String execArg;
        String execCond;
        if (!policyAllowed) {
            execVote = VoteType.REJECT;
            execArg = "ExecutionAgent standing down: constitutional policy veto prevents remediation.";
            execCond = "None (halted)";
        } else if (session.getExecutionMode() == ExecutionMode.SIMULATION) {
            execVote = VoteType.APPROVE;
            execArg = String.format(Locale.ROOT,
                    "Dry-run simulation ready for '%s' on %s. Estimated monthly savings $%.2f with 0 real infrastructure mutations.",
                    session.getProposedAction(), session.getResourceId(), savings
            );
            execCond = "Simulation mode only (no cloud mutation)";
        } else if (session.getExecutionMode() == ExecutionMode.AUTONOMOUS && !humanApprovalRequired && blastRadius < 40.0) {
            execVote = VoteType.APPROVE;
            execArg = "Consensus achieved without blockers. ExecutionAgent authorized to create pre-action snapshot and apply remediation autonomously.";
            execCond = "Auto-snapshot + post-action ChatOps notification";
        } else {
            execVote = VoteType.APPROVE_WITH_CONDITIONS;
            execArg = "ExecutionAgent armed with signed AnalysisAgent HMAC token. Awaiting FinOps Human-in-the-Loop approval to create snapshot and execute.";
            execCond = "Awaiting /approve decision via ChatOps or API";
        }

        transcript.add(CommitteeDiscussionMessage.builder()
                .correlationId(corrId)
                .roundNumber(4)
                .speakerAgent(AgentRole.EXECUTION_AGENT.name())
                .speakerTitle("Controlled Remediation Executor")
                .stance(execVote)
                .argument(execArg)
                .proposedCondition(execCond)
                .confidenceScore(0.95)
                .timestamp(Instant.now())
                .build());

        // Compute vote tallies on session
        int votesFor = (int) transcript.stream()
                .filter(m -> m.getStance() == VoteType.APPROVE || m.getStance() == VoteType.APPROVE_WITH_CONDITIONS)
                .count();
        int votesAgainst = (int) transcript.stream()
                .filter(m -> m.getStance() == VoteType.REJECT)
                .count();

        session.setVotesFor(votesFor);
        session.setVotesAgainst(votesAgainst);
        session.setCommitteeConsensus(resolveConsensusLabel(policyAllowed, session.getExecutionMode(), humanApprovalRequired, blastRadius, votesFor, transcript.size()));
        session.setDiscussionSummary(buildDiscussionSummary(session, transcript));

        return transcript;
    }

    @Override
    public String buildDiscussionSummary(AgentDecisionSession session, List<CommitteeDiscussionMessage> messages) {
        String verdict = session.getCommitteeConsensus() != null ? session.getCommitteeConsensus() : "PENDING";
        double savings = session.getEstimatedMonthlySavings() != null ? session.getEstimatedMonthlySavings() : 0.0;
        double blast = session.getBlastRadiusScore() != null ? session.getBlastRadiusScore() : 0.0;
        return String.format(Locale.ROOT,
                "Committee (%d rounds, %d/%d votes in favor) reached verdict [%s] for '%s' on %s (savings=$%.2f/mo, blastRadius=%.1f/100).",
                messages.size(),
                session.getVotesFor() != null ? session.getVotesFor() : 0,
                messages.size(),
                verdict,
                session.getProposedAction(),
                session.getResourceId(),
                savings,
                blast
        );
    }

    private String resolveConsensusLabel(
            boolean policyAllowed,
            ExecutionMode mode,
            boolean humanApprovalRequired,
            double blastRadius,
            int votesFor,
            int total) {
        if (!policyAllowed) {
            return "VETOED_BY_POLICY";
        }
        if (mode == ExecutionMode.SIMULATION) {
            return String.format("%d/%d_CONSENSUS_SIMULATION", votesFor, total);
        }
        if (mode == ExecutionMode.AUTONOMOUS && !humanApprovalRequired && blastRadius < 40.0) {
            return String.format("%d/%d_CONSENSUS_AUTONOMOUS_EXEC", votesFor, total);
        }
        return String.format("%d/%d_CONDITIONAL_AWAITING_HITL", votesFor, total);
    }
}
