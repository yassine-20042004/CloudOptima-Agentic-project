package com.cloudoptima.agent.agent;

import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.ExecutionMode;

/**
 * EF-AGC-02: Agent Analyse évaluant l'impact (graphe de dépendances, blast radius, économies)
 * et émettant un jeton d'approbation signé.
 */
public interface AnalysisAgent extends FinOpsAgent {

    AgentDecisionSession evaluateImpactAndSign(AgentInterMessage signal, ExecutionMode executionMode);
}
