package com.cloudoptima.agent.service;

import com.cloudoptima.agent.dto.*;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.CommitteeDiscussionMessage;
import com.cloudoptima.agent.model.FinOpsPolicy;
import com.cloudoptima.agent.model.ImmutableAuditLog;

import java.util.List;

/**
 * Interface principale d'orchestration du Comité d'Agents IA (EF-AGC-01..08).
 */
public interface AgentOrchestratorService {

    AgentDecisionSession handleAnomaly(AnomalyDetectedEvent anomaly, boolean dryRunSimulation);

    AgentDecisionSession submitManualProposal(AgentProposalRequest request);

    CommitteeSessionResponse conveneCommittee(CostSituationRequest request);

    CommitteeSessionResponse conveneDemoCommittee();

    CommitteeSessionResponse getCommitteeSession(String correlationId);

    List<CommitteeDiscussionMessage> getSessionDiscussion(String correlationId);

    CommitteeDiscussionMessage addCommitteeComment(String correlationId, CommitteeCommentRequest comment);

    AgentDecisionSession approveAndExecute(String correlationId, HumanApprovalRequest approval);

    AgentDecisionSession rejectSession(String correlationId, HumanApprovalRequest rejection);

    List<AgentDecisionSession> getAllSessions();

    List<ImmutableAuditLog> getAuditLogs();

    FinOpsPolicy createPolicy(PolicyCreateRequest request);

    List<FinOpsPolicy> getAllPolicies();

    void deletePolicy(Long id);
}
