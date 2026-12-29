package com.cloudoptima.agent.service.impl;

import com.cloudoptima.agent.agent.AnalysisAgent;
import com.cloudoptima.agent.agent.ExecutionAgent;
import com.cloudoptima.agent.agent.TelemetryAgent;
import com.cloudoptima.agent.committee.CommitteeDeliberationEngine;
import com.cloudoptima.agent.dto.*;
import com.cloudoptima.agent.exception.SessionNotFoundException;
import com.cloudoptima.agent.messaging.AgentKafkaProducer;
import com.cloudoptima.agent.messaging.AgentRabbitProducer;
import com.cloudoptima.agent.model.*;
import com.cloudoptima.agent.policy.PolicyEvaluator;
import com.cloudoptima.agent.repository.AgentDecisionSessionRepository;
import com.cloudoptima.agent.repository.CommitteeDiscussionRepository;
import com.cloudoptima.agent.repository.FinOpsPolicyRepository;
import com.cloudoptima.agent.repository.ImmutableAuditLogRepository;
import com.cloudoptima.agent.service.AgentOrchestratorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;

@Service
public class AgentOrchestratorServiceImpl implements AgentOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(AgentOrchestratorServiceImpl.class);

    private final TelemetryAgent telemetryAgent;
    private final AnalysisAgent analysisAgent;
    private final ExecutionAgent executionAgent;
    private final CommitteeDeliberationEngine deliberationEngine;
    private final PolicyEvaluator policyEvaluator;
    private final AgentDecisionSessionRepository sessionRepository;
    private final CommitteeDiscussionRepository discussionRepository;
    private final FinOpsPolicyRepository policyRepository;
    private final ImmutableAuditLogRepository auditLogRepository;
    private final AgentKafkaProducer kafkaProducer;
    private final AgentRabbitProducer rabbitProducer;

    public AgentOrchestratorServiceImpl(
            TelemetryAgent telemetryAgent,
            AnalysisAgent analysisAgent,
            ExecutionAgent executionAgent,
            CommitteeDeliberationEngine deliberationEngine,
            PolicyEvaluator policyEvaluator,
            AgentDecisionSessionRepository sessionRepository,
            CommitteeDiscussionRepository discussionRepository,
            FinOpsPolicyRepository policyRepository,
            ImmutableAuditLogRepository auditLogRepository,
            AgentKafkaProducer kafkaProducer,
            AgentRabbitProducer rabbitProducer) {
        this.telemetryAgent = telemetryAgent;
        this.analysisAgent = analysisAgent;
        this.executionAgent = executionAgent;
        this.deliberationEngine = deliberationEngine;
        this.policyEvaluator = policyEvaluator;
        this.sessionRepository = sessionRepository;
        this.discussionRepository = discussionRepository;
        this.policyRepository = policyRepository;
        this.auditLogRepository = auditLogRepository;
        this.kafkaProducer = kafkaProducer;
        this.rabbitProducer = rabbitProducer;
    }

    @Override
    @Transactional
    public AgentDecisionSession handleAnomaly(AnomalyDetectedEvent anomaly, boolean dryRunSimulation) {
        ExecutionMode mode = dryRunSimulation ? ExecutionMode.SIMULATION : ExecutionMode.SUPERVISED;
        return runCommitteePipeline(anomaly, mode);
    }

    @Override
    @Transactional
    public AgentDecisionSession submitManualProposal(AgentProposalRequest request) {
        AnomalyDetectedEvent event = AnomalyDetectedEvent.builder()
                .correlationId(UUID.randomUUID().toString())
                .resourceId(request.getResourceId())
                .provider(request.getProvider())
                .resourceType(request.getResourceType())
                .team(request.getTeam())
                .environment(request.getEnvironment())
                .anomalyType(request.getAnomalyType() != null ? request.getAnomalyType() : "MANUAL_OPTIMIZATION")
                .actualCost(request.getActualCost())
                .estimatedMonthlySavings(request.getEstimatedMonthlySavings() != null ? request.getEstimatedMonthlySavings() : 150.0)
                .recommendedAction(request.getRecommendedAction())
                .severity("HIGH")
                .detectedAt(Instant.now())
                .build();

        ExecutionMode mode = request.getExecutionMode() != null ? request.getExecutionMode() : ExecutionMode.SUPERVISED;
        return runCommitteePipeline(event, mode);
    }

    @Override
    @Transactional
    public CommitteeSessionResponse conveneCommittee(CostSituationRequest request) {
        double actualCost = request.getActualCost() != null ? request.getActualCost() : 0.0;
        double expectedCost = request.getExpectedCost() != null ? request.getExpectedCost() : actualCost * 0.4;
        double savings = request.getEstimatedMonthlySavings() != null
                ? request.getEstimatedMonthlySavings()
                : Math.max(50.0, actualCost - expectedCost);

        AnomalyDetectedEvent event = AnomalyDetectedEvent.builder()
                .correlationId(UUID.randomUUID().toString())
                .resourceId(request.getResourceId())
                .provider(request.getProvider())
                .resourceType(request.getResourceType() != null ? request.getResourceType() : "COMPUTE_VM")
                .team(request.getTeam() != null ? request.getTeam() : "shared-platform")
                .environment(request.getEnvironment() != null ? request.getEnvironment() : "staging")
                .anomalyType(request.getAnomalyType() != null ? request.getAnomalyType() : "COST_SPIKE")
                .anomalyScore(0.92)
                .actualCost(actualCost)
                .expectedCost(expectedCost)
                .estimatedMonthlySavings(savings)
                .recommendedAction(request.getRecommendedAction())
                .severity(request.getSeverity() != null ? request.getSeverity() : "HIGH")
                .detectedAt(Instant.now())
                .build();

        ExecutionMode mode = request.getExecutionMode() != null ? request.getExecutionMode() : ExecutionMode.SUPERVISED;
        AgentDecisionSession session = runCommitteePipeline(event, mode);
        return getCommitteeSession(session.getCorrelationId());
    }

    @Override
    @Transactional
    public CommitteeSessionResponse conveneDemoCommittee() {
        CostSituationRequest demo = CostSituationRequest.builder()
                .resourceId("i-0gpu9918aa3300112")
                .provider("AWS")
                .resourceType("GPU_INSTANCE")
                .team("ai-labs")
                .environment("staging")
                .actualCost(3890.0)
                .expectedCost(950.0)
                .estimatedMonthlySavings(1945.0)
                .cpuUtilization(3.1)
                .anomalyType("IDLE_GPU")
                .severity("CRITICAL")
                .recommendedAction("DOWNSIZE_GPU_INSTANCE")
                .situationDescription("p4d.24xlarge GPU cluster running at 3.1% CPU utilization over 72h")
                .executionMode(ExecutionMode.SUPERVISED)
                .build();
        return conveneCommittee(demo);
    }

    @Override
    public CommitteeSessionResponse getCommitteeSession(String correlationId) {
        AgentDecisionSession session = sessionRepository.findByCorrelationId(correlationId)
                .orElseThrow(() -> new SessionNotFoundException("Session not found: " + correlationId));
        List<CommitteeDiscussionMessage> discussion =
                discussionRepository.findByCorrelationIdOrderByRoundNumberAscTimestampAsc(correlationId);
        List<ImmutableAuditLog> auditTrail =
                auditLogRepository.findByCorrelationIdOrderByTimestampAsc(correlationId);

        return CommitteeSessionResponse.builder()
                .session(session)
                .discussion(discussion)
                .auditTrail(auditTrail)
                .build();
    }

    @Override
    public List<CommitteeDiscussionMessage> getSessionDiscussion(String correlationId) {
        if (sessionRepository.findByCorrelationId(correlationId).isEmpty()) {
            throw new SessionNotFoundException("Session not found: " + correlationId);
        }
        return discussionRepository.findByCorrelationIdOrderByRoundNumberAscTimestampAsc(correlationId);
    }

    @Override
    @Transactional
    public CommitteeDiscussionMessage addCommitteeComment(String correlationId, CommitteeCommentRequest comment) {
        AgentDecisionSession session = sessionRepository.findByCorrelationId(correlationId)
                .orElseThrow(() -> new SessionNotFoundException("Session not found: " + correlationId));

        List<CommitteeDiscussionMessage> existing =
                discussionRepository.findByCorrelationIdOrderByRoundNumberAscTimestampAsc(correlationId);
        int nextRound = existing.stream().mapToInt(CommitteeDiscussionMessage::getRoundNumber).max().orElse(0) + 1;

        VoteType stance = comment.getStance() != null ? comment.getStance() : VoteType.ABSTAIN;
        CommitteeDiscussionMessage savedMsg = discussionRepository.save(CommitteeDiscussionMessage.builder()
                .correlationId(correlationId)
                .roundNumber(nextRound)
                .speakerAgent(comment.getAuthor())
                .speakerTitle(comment.getRoleTitle() != null ? comment.getRoleTitle() : "FinOps Committee Participant")
                .stance(stance)
                .argument(comment.getArgument())
                .proposedCondition(comment.getProposedCondition())
                .confidenceScore(1.0)
                .timestamp(Instant.now())
                .build());

        if (stance == VoteType.APPROVE || stance == VoteType.APPROVE_WITH_CONDITIONS) {
            session.setVotesFor((session.getVotesFor() != null ? session.getVotesFor() : 0) + 1);
        } else if (stance == VoteType.REJECT) {
            session.setVotesAgainst((session.getVotesAgainst() != null ? session.getVotesAgainst() : 0) + 1);
        }
        session.setUpdatedAt(Instant.now());
        sessionRepository.save(session);

        appendAudit(correlationId, comment.getAuthor(), "COMMITTEE_COMMENT", stance.name(), comment.getArgument());
        return savedMsg;
    }

    private AgentDecisionSession runCommitteePipeline(AnomalyDetectedEvent anomaly, ExecutionMode mode) {
        // 1. Agent Télémétrie (lecture seule) -> émet signal Kafka
        AgentInterMessage telemetrySignal = telemetryAgent.scanAndEmitSignal(anomaly);
        kafkaProducer.publishTelemetrySignal(telemetrySignal);
        appendAudit(telemetrySignal.getCorrelationId(), AgentRole.TELEMETRY_AGENT.name(),
                "SIGNAL_EMITTED", telemetrySignal.getProposal(),
                "Resource=" + anomaly.getResourceId() + " Cost=" + anomaly.getActualCost());

        // 2. Agent Analyse -> évalue blast radius, dépendances et signe le jeton
        AgentDecisionSession session = analysisAgent.evaluateImpactAndSign(telemetrySignal, mode);

        // 3. Évaluation par le moteur de politiques YAML
        List<FinOpsPolicy> activePolicies = policyRepository.findByActiveTrue();
        boolean allowed = policyEvaluator.isProposalAllowed(session, activePolicies);
        boolean humanApprovalRequired = policyEvaluator.requiresHumanApproval(session, activePolicies);

        // 4. Délibération complète du Comité d'Agents FinOps (4 tours structurés)
        List<CommitteeDiscussionMessage> discussion = deliberationEngine.deliberate(
                anomaly, telemetrySignal, session, activePolicies, allowed, humanApprovalRequired
        );
        discussionRepository.saveAll(discussion);
        log.info("Committee deliberation completed for [{}]: {}", session.getCorrelationId(), session.getDiscussionSummary());

        if (!allowed) {
            session.setStatus(DecisionStatus.REJECTED_BY_POLICY);
            AgentDecisionSession rejected = sessionRepository.save(session);
            appendAudit(rejected.getCorrelationId(), "POLICY_ENGINE", "POLICY_BLOCKED",
                    rejected.getProposedAction(), "Blocked by YAML policy constraints");
            return rejected;
        }

        if (mode == ExecutionMode.SIMULATION) {
            session = executionAgent.executeWithSafeguard(session);
            AgentDecisionSession savedSim = sessionRepository.save(session);
            appendAudit(savedSim.getCorrelationId(), AgentRole.EXECUTION_AGENT.name(),
                    "DRY_RUN_SIMULATION", savedSim.getProposedAction(), savedSim.getSimulationImpactSummary());
            return savedSim;
        }

        // Mode Autonome autorisé uniquement si faible blast radius (< 40) et sans approbation humaine requise par politique
        if (mode == ExecutionMode.AUTONOMOUS && !humanApprovalRequired
                && session.getBlastRadiusScore() != null && session.getBlastRadiusScore() < 40.0) {
            AgentDecisionSession executed = executionAgent.executeWithSafeguard(session);
            AgentDecisionSession savedAuto = sessionRepository.save(executed);

            kafkaProducer.publishDecision(AgentInterMessage.builder()
                    .correlationId(savedAuto.getCorrelationId())
                    .senderAgent(AgentRole.EXECUTION_AGENT)
                    .timestamp(Instant.now())
                    .proposal(savedAuto.getProposedAction())
                    .evidence(Map.of(
                            "mode", "AUTONOMOUS",
                            "snapshotBackupId", savedAuto.getSnapshotBackupId()
                    ))
                    .build());

            appendAudit(savedAuto.getCorrelationId(), AgentRole.EXECUTION_AGENT.name(),
                    "AUTONOMOUS_ACTION_EXECUTED", savedAuto.getProposedAction(),
                    "Autonomous consensus execution with snapshot " + savedAuto.getSnapshotBackupId());

            rabbitProducer.sendChatOpsNotification(ChatOpsNotificationMessage.builder()
                    .correlationId(savedAuto.getCorrelationId())
                    .channel("SLACK_FINOPS")
                    .team(savedAuto.getTeam())
                    .resourceId(savedAuto.getResourceId())
                    .proposedAction(savedAuto.getProposedAction())
                    .estimatedMonthlySavings(savedAuto.getEstimatedMonthlySavings())
                    .status(savedAuto.getStatus().name())
                    .message("Autonomous low-risk execution completed with snapshot " + savedAuto.getSnapshotBackupId())
                    .build());

            return savedAuto;
        }

        // Mode Supervisé (ou Autonome à fort impact) : attente approbation humaine via RabbitMQ ChatOps
        session.setStatus(DecisionStatus.AWAITING_HUMAN_APPROVAL);
        AgentDecisionSession saved = sessionRepository.save(session);

        kafkaProducer.publishProposal(AgentInterMessage.builder()
                .correlationId(saved.getCorrelationId())
                .senderAgent(AgentRole.ANALYSIS_AGENT)
                .timestamp(Instant.now())
                .proposal(saved.getProposedAction())
                .evidence(Map.of(
                        "blastRadius", saved.getBlastRadiusScore(),
                        "estimatedSavings", saved.getEstimatedMonthlySavings(),
                        "committeeConsensus", saved.getCommitteeConsensus(),
                        "approvalToken", saved.getApprovalToken()
                ))
                .build());

        appendAudit(saved.getCorrelationId(), AgentRole.ANALYSIS_AGENT.name(),
                "PROPOSAL_SIGNED", saved.getProposedAction(), saved.getDiscussionSummary());

        rabbitProducer.sendHumanApprovalRequest(ChatOpsNotificationMessage.builder()
                .correlationId(saved.getCorrelationId())
                .channel("SLACK_FINOPS")
                .team(saved.getTeam())
                .resourceId(saved.getResourceId())
                .proposedAction(saved.getProposedAction())
                .estimatedMonthlySavings(saved.getEstimatedMonthlySavings())
                .status(saved.getStatus().name())
                .message("Committee verdict [" + saved.getCommitteeConsensus() + "] awaits human approval")
                .build());

        return saved;
    }

    @Override
    @Transactional
    public AgentDecisionSession approveAndExecute(String correlationId, HumanApprovalRequest approval) {
        AgentDecisionSession session = sessionRepository.findByCorrelationId(correlationId)
                .orElseThrow(() -> new SessionNotFoundException("Session not found: " + correlationId));

        if (session.getStatus() != DecisionStatus.AWAITING_HUMAN_APPROVAL) {
            throw new IllegalStateException("Session " + correlationId + " cannot be approved from state " + session.getStatus());
        }

        session.setStatus(DecisionStatus.APPROVED);
        session.setApprovedBy(approval.getApprover());
        session.setUpdatedAt(Instant.now());

        AgentDecisionSession executed = executionAgent.executeWithSafeguard(session);
        executed.setVotesFor((executed.getVotesFor() != null ? executed.getVotesFor() : 0) + 1);
        executed.setCommitteeConsensus("HUMAN_APPROVED_AND_EXECUTED");
        AgentDecisionSession saved = sessionRepository.save(executed);

        List<CommitteeDiscussionMessage> existing =
                discussionRepository.findByCorrelationIdOrderByRoundNumberAscTimestampAsc(correlationId);
        int nextRound = existing.stream().mapToInt(CommitteeDiscussionMessage::getRoundNumber).max().orElse(4) + 1;

        discussionRepository.save(CommitteeDiscussionMessage.builder()
                .correlationId(correlationId)
                .roundNumber(nextRound)
                .speakerAgent("HUMAN_IN_THE_LOOP")
                .speakerTitle("FinOps Approver (" + approval.getApprover() + ")")
                .stance(VoteType.APPROVE)
                .argument("Approved by " + approval.getApprover()
                        + (approval.getComment() != null ? " — " + approval.getComment() : "")
                        + ". ExecutionAgent executed with backup snapshot " + saved.getSnapshotBackupId() + ".")
                .proposedCondition("Snapshot backup created: " + saved.getSnapshotBackupId())
                .confidenceScore(1.0)
                .timestamp(Instant.now())
                .build());

        kafkaProducer.publishDecision(AgentInterMessage.builder()
                .correlationId(saved.getCorrelationId())
                .senderAgent(AgentRole.EXECUTION_AGENT)
                .timestamp(Instant.now())
                .proposal(saved.getProposedAction())
                .evidence(Map.of(
                        "snapshotBackupId", saved.getSnapshotBackupId(),
                        "approvedBy", saved.getApprovedBy()
                ))
                .build());

        appendAudit(saved.getCorrelationId(), AgentRole.EXECUTION_AGENT.name(),
                "ACTION_EXECUTED", saved.getProposedAction(),
                "ApprovedBy=" + saved.getApprovedBy() + " Snapshot=" + saved.getSnapshotBackupId());

        rabbitProducer.sendChatOpsNotification(ChatOpsNotificationMessage.builder()
                .correlationId(saved.getCorrelationId())
                .channel("SLACK_FINOPS")
                .team(saved.getTeam())
                .resourceId(saved.getResourceId())
                .proposedAction(saved.getProposedAction())
                .estimatedMonthlySavings(saved.getEstimatedMonthlySavings())
                .status(saved.getStatus().name())
                .message("Action executed safely with snapshot " + saved.getSnapshotBackupId())
                .build());

        return saved;
    }

    @Override
    @Transactional
    public AgentDecisionSession rejectSession(String correlationId, HumanApprovalRequest rejection) {
        AgentDecisionSession session = sessionRepository.findByCorrelationId(correlationId)
                .orElseThrow(() -> new SessionNotFoundException("Session not found: " + correlationId));

        if (session.getStatus() != DecisionStatus.AWAITING_HUMAN_APPROVAL) {
            throw new IllegalStateException("Session " + correlationId + " cannot be rejected from state " + session.getStatus());
        }

        session.setStatus(DecisionStatus.REJECTED_BY_HUMAN);
        session.setApprovedBy(rejection.getApprover());
        session.setVotesAgainst((session.getVotesAgainst() != null ? session.getVotesAgainst() : 0) + 1);
        session.setCommitteeConsensus("REJECTED_BY_HUMAN");
        session.setUpdatedAt(Instant.now());
        AgentDecisionSession saved = sessionRepository.save(session);

        List<CommitteeDiscussionMessage> existing =
                discussionRepository.findByCorrelationIdOrderByRoundNumberAscTimestampAsc(correlationId);
        int nextRound = existing.stream().mapToInt(CommitteeDiscussionMessage::getRoundNumber).max().orElse(4) + 1;

        discussionRepository.save(CommitteeDiscussionMessage.builder()
                .correlationId(correlationId)
                .roundNumber(nextRound)
                .speakerAgent("HUMAN_IN_THE_LOOP")
                .speakerTitle("FinOps Approver (" + rejection.getApprover() + ")")
                .stance(VoteType.REJECT)
                .argument("Rejected by " + rejection.getApprover()
                        + (rejection.getComment() != null ? " — Reason: " + rejection.getComment() : "."))
                .proposedCondition("No cloud remediation applied")
                .confidenceScore(1.0)
                .timestamp(Instant.now())
                .build());

        appendAudit(saved.getCorrelationId(), "HUMAN_IN_THE_LOOP", "ACTION_REJECTED",
                saved.getProposedAction(), "Rejected by " + rejection.getApprover() + ": " + rejection.getComment());

        rabbitProducer.sendChatOpsNotification(ChatOpsNotificationMessage.builder()
                .correlationId(saved.getCorrelationId())
                .channel("SLACK_FINOPS")
                .team(saved.getTeam())
                .resourceId(saved.getResourceId())
                .proposedAction(saved.getProposedAction())
                .estimatedMonthlySavings(saved.getEstimatedMonthlySavings())
                .status(saved.getStatus().name())
                .message("Remediation rejected by " + rejection.getApprover())
                .build());

        return saved;
    }

    @Override
    public List<AgentDecisionSession> getAllSessions() {
        return sessionRepository.findAll();
    }

    @Override
    public List<ImmutableAuditLog> getAuditLogs() {
        return auditLogRepository.findAll();
    }

    @Override
    @Transactional
    public FinOpsPolicy createPolicy(PolicyCreateRequest request) {
        FinOpsPolicy policy = FinOpsPolicy.builder()
                .policyName(request.getPolicyName())
                .yamlRule(request.getYamlRule())
                .scopeTeam(request.getScopeTeam())
                .scopeEnvironment(request.getScopeEnvironment())
                .maxBlastRadius(request.getMaxBlastRadius() != null ? request.getMaxBlastRadius() : 75.0)
                .requireHumanApproval(request.getRequireHumanApproval() != null ? request.getRequireHumanApproval() : true)
                .autoSnapshotEnabled(request.getAutoSnapshotEnabled() != null ? request.getAutoSnapshotEnabled() : true)
                .active(true)
                .build();
        return policyRepository.save(policy);
    }

    @Override
    public List<FinOpsPolicy> getAllPolicies() {
        return policyRepository.findAll();
    }

    @Override
    @Transactional
    public void deletePolicy(Long id) {
        if (!policyRepository.existsById(id)) {
            throw new SessionNotFoundException("Policy not found with id: " + id);
        }
        policyRepository.deleteById(id);
    }

    private void appendAudit(String correlationId, String actorAgent, String eventType, String action, String summary) {
        String previousHash = auditLogRepository.findTopByOrderByIdDesc()
                .map(ImmutableAuditLog::getEntryHash)
                .orElse("GENESIS_HASH_0000");

        Instant now = Instant.now();
        String raw = previousHash + "|" + correlationId + "|" + actorAgent + "|" + eventType + "|" + action + "|" + now;
        String entryHash = sha256(raw);

        ImmutableAuditLog entry = auditLogRepository.save(ImmutableAuditLog.builder()
                .correlationId(correlationId)
                .actorAgent(actorAgent)
                .eventType(eventType)
                .action(action)
                .previousHash(previousHash)
                .entryHash(entryHash)
                .payloadSummary(summary)
                .timestamp(now)
                .build());

        kafkaProducer.publishAuditEvent(entry);
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
