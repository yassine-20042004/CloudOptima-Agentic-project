package com.cloudoptima.agent.consensus;

import com.cloudoptima.agent.model.AgentDecisionSession;

/**
 * Interface du mécanisme de consensus constitutionnel entre agents et validation humaine (EF-AGC-04, EF-AGC-06).
 */
public interface ConsensusEngine {

    String issueSignedApprovalToken(AgentDecisionSession session);

    boolean verifyConstitutionalConsensus(AgentDecisionSession session);
}
