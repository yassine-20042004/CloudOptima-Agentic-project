package com.cloudoptima.agent.committee;

import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.CommitteeDiscussionMessage;
import com.cloudoptima.agent.model.FinOpsPolicy;

import java.util.List;

/**
 * Interface du moteur de délibération du Comité d'Agents FinOps.
 * Chaque situation de coût est discutée en plusieurs tours entre les agents spécialisés
 * avant d'aboutir à un vote de consensus et à une décision contrôlée.
 */
public interface CommitteeDeliberationEngine {

    List<CommitteeDiscussionMessage> deliberate(
            AnomalyDetectedEvent costSituation,
            AgentInterMessage telemetrySignal,
            AgentDecisionSession session,
            List<FinOpsPolicy> activePolicies,
            boolean policyAllowed,
            boolean humanApprovalRequired
    );

    String buildDiscussionSummary(AgentDecisionSession session, List<CommitteeDiscussionMessage> messages);
}
