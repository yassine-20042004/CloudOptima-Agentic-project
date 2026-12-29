package com.cloudoptima.agent.policy;

import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.FinOpsPolicy;

import java.util.List;

/**
 * Interface du moteur d'évaluation des politiques YAML FinOps.
 */
public interface PolicyEvaluator {

    boolean isProposalAllowed(AgentDecisionSession session, List<FinOpsPolicy> policies);

    boolean requiresHumanApproval(AgentDecisionSession session, List<FinOpsPolicy> policies);
}
