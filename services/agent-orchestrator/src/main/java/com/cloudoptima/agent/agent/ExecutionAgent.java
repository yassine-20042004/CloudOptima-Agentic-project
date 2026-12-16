package com.cloudoptima.agent.agent;

import com.cloudoptima.agent.model.AgentDecisionSession;

/**
 * EF-AGC-03 & EF-AGC-06: Agent Exécution soumis aux politiques de sécurité constitutionnelles.
 * Ne peut jamais agir sans un jeton signé par l'Agent Analyse et validation humaine (en mode supervisé).
 */
public interface ExecutionAgent extends FinOpsAgent {

    AgentDecisionSession executeWithSafeguard(AgentDecisionSession session);
}
