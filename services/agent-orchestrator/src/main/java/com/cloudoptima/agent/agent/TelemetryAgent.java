package com.cloudoptima.agent.agent;

import com.cloudoptima.agent.dto.AgentInterMessage;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;

/**
 * EF-AGC-01: Agent Télémétrie (lecture seule) identifiant les candidats à l'optimisation.
 */
public interface TelemetryAgent extends FinOpsAgent {

    AgentInterMessage scanAndEmitSignal(AnomalyDetectedEvent anomaly);
}
