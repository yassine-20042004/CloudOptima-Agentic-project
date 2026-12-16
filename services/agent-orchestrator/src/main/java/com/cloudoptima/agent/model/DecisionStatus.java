package com.cloudoptima.agent.model;

public enum DecisionStatus {
    SIGNAL_RECEIVED,
    ANALYZED_CONSENSUS_OK,
    REJECTED_BY_POLICY,
    AWAITING_HUMAN_APPROVAL,
    APPROVED,
    EXECUTED,
    SIMULATED_DRY_RUN,
    REJECTED_BY_HUMAN
}
