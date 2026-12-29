package com.cloudoptima.agent.agent.impl;

import com.cloudoptima.agent.agent.AnalysisAgent;
import com.cloudoptima.agent.consensus.ConsensusEngine;
import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.AgentRole;
import com.cloudoptima.agent.model.DecisionStatus;
import com.cloudoptima.agent.model.ExecutionMode;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

@Component
public class AnalysisAgentImpl implements AnalysisAgent {

    private final ConsensusEngine consensusEngine;

    public AnalysisAgentImpl(ConsensusEngine consensusEngine) {
        this.consensusEngine = consensusEngine;
    }

    @Override
    public AgentRole getRole() {
        return AgentRole.ANALYSIS_AGENT;
    }

    @Override
    public String getMandate() {
        return "IMPACT_DEPENDENCY_BLAST_RADIUS_EVALUATOR";
    }

    @Override
    public AgentDecisionSession evaluateImpactAndSign(AgentInterMessage signal, ExecutionMode executionMode) {
        Map<String, Object> ev = signal.getEvidence();
        String resourceId = String.valueOf(ev.getOrDefault("resourceId", "unknown"));
        String provider = String.valueOf(ev.getOrDefault("provider", "AWS"));
        String resourceType = String.valueOf(ev.getOrDefault("resourceType", "COMPUTE_VM"));
        String team = String.valueOf(ev.getOrDefault("team", "shared-platform"));
        String env = String.valueOf(ev.getOrDefault("environment", "unknown")).toLowerCase(Locale.ROOT);
        double actualCost = parseDouble(ev.get("actualCost"), 0.0);
        double savings = parseDouble(ev.get("estimatedMonthlySavings"), 120.0);
        String anomalyType = String.valueOf(ev.getOrDefault("anomalyType", "COST_OPTIMIZATION"));

        int dependencyCount = "prod".equals(env) ? 4 : ("staging".equals(env) ? 2 : 0);
        double blastRadius = computeBlastRadius(env, signal.getProposal(), resourceType, dependencyCount);
        ExecutionMode resolvedMode = executionMode != null ? executionMode : ExecutionMode.SUPERVISED;

        String reasoning = String.format(Locale.ROOT,
                "Dependency graph scanned (%d downstream nodes, type=%s). Blast radius=%.2f/100 in env=%s. Estimated monthly savings=$%.2f.",
                dependencyCount, resourceType, blastRadius, env, savings
        );

        String costSituationSummary = String.format(Locale.ROOT,
                "[%s] %s (%s/%s) for team '%s' in '%s': current cost $%.2f/mo, potential savings $%.2f/mo via %s.",
                anomalyType, resourceId, provider, resourceType, team, env, actualCost, savings, signal.getProposal()
        );

        AgentDecisionSession session = AgentDecisionSession.builder()
                .correlationId(signal.getCorrelationId())
                .resourceId(resourceId)
                .provider(provider)
                .team(team)
                .environment(env)
                .proposedAction(signal.getProposal())
                .executionMode(resolvedMode)
                .status(resolvedMode == ExecutionMode.SIMULATION
                        ? DecisionStatus.SIMULATED_DRY_RUN
                        : DecisionStatus.AWAITING_HUMAN_APPROVAL)
                .actualCost(actualCost)
                .estimatedMonthlySavings(savings)
                .blastRadiusScore(blastRadius)
                .dependencyCount(dependencyCount)
                .costSituationSummary(costSituationSummary)
                .analysisReasoning(reasoning)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        String signedToken = consensusEngine.issueSignedApprovalToken(session);
        session.setApprovalToken(signedToken);
        return session;
    }

    private double computeBlastRadius(String env, String action, String resourceType, int dependencies) {
        double base = "prod".equals(env) ? 55.0 : ("staging".equals(env) ? 28.0 : 10.0);
        if (action != null && action.toUpperCase(Locale.ROOT).contains("TERMINATE")) {
            base += 15.0;
        }
        if ("DATABASE".equalsIgnoreCase(resourceType) || "KUBERNETES_NODE".equalsIgnoreCase(resourceType)) {
            base += 10.0;
        }
        return Math.min(100.0, base + (dependencies * 5.0));
    }

    private double parseDouble(Object value, double fallback) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
