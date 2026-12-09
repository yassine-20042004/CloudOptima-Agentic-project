package com.cloudoptima.agent.agent;

import com.cloudoptima.agent.model.AgentRole;

/**
 * Interface commune des membres du Comité d'Agents IA (séparation des pouvoirs).
 */
public interface FinOpsAgent {

    AgentRole getRole();

    String getMandate();
}
