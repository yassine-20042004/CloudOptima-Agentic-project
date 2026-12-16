package com.cloudoptima.agent.service.impl;

import com.cloudoptima.agent.agent.AnalysisAgent;
import com.cloudoptima.agent.agent.ExecutionAgent;
import com.cloudoptima.agent.agent.TelemetryAgent;
import com.cloudoptima.agent.dto.*;
import com.cloudoptima.agent.exception.SessionNotFoundException;
import com.cloudoptima.agent.messaging.AgentKafkaProducer;
import com.cloudoptima.agent.messaging.AgentRabbitProducer;
import com.cloudoptima.agent.model.*;
import com.cloudoptima.agent.policy.PolicyEvaluator;
import com.cloudoptima.agent.repository.AgentDecisionSessionRepository;
import com.cloudoptima.agent.repository.FinOpsPolicyRepository;
import com.cloudoptima.agent.repository.ImmutableAuditLogRepository;
import com.cloudoptima.agent.service.AgentOrchestratorService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AgentOrchestratorServiceImpl implements AgentOrchestratorService {

    private final TelemetryAgent telemetryAgent;
    private final AnalysisAgent analysisAgent;
    private final ExecutionAgent executionAgent;
    private final PolicyEvaluator policyEvaluator;
    private final AgentDecisionSessionRepository sessionRepository;
    private final FinOpsPolicyRepository policyRepository;
    private final ImmutableAuditLogRepository auditLogRepository;
    private final AgentKafkaProducer kafkaProducer;
    private final AgentRabbitProducer rabbitProducer;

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

        // En mode supervisé (MVP par défaut), attente approbation humaine via RabbitMQ ChatOps
        AgentDecisionSession saved = sessionRepository.save(session);
        kafkaProducer.publishProposal(AgentInterMessage.builder()
                .correlationId(saved.getCorrelationId())
                .senderAgent(AgentRole.ANALYSIS_AGENT)
                .timestamp(Instant.now())
                .proposal(saved.getProposedAction())
                .evidence(Map.of(
                        "blastRadius", saved.getBlastRadiusScore(),
                        "estimatedSavings", saved.getEstimatedMonthlySavings(),
                        "approvalToken", saved.getApprovalToken()
                ))
                .build());

        appendAudit(saved.getCorrelationId(), AgentRole.ANALYSIS_AGENT.name(),
                "PROPOSAL_SIGNED", saved.getProposedAction(), saved.getAnalysisReasoning());

        rabbitProducer.sendHumanApprovalRequest(ChatOpsNotificationMessage.builder()
                .correlationId(saved.getCorrelationId())
                .channel("SLACK_FINOPS")
                .team(saved.getTeam())
                .resourceId(saved.getResourceId())
                .proposedAction(saved.getProposedAction())
                .estimatedMonthlySavings(saved.getEstimatedMonthlySavings())
                .status(saved.getStatus().name())
                .message("Human approval required before ExecutionAgent remediation")
                .build());

        return saved;
    }

    @Override
    @Transactional
    public AgentDecisionSession approveAndExecute(String correlationId, HumanApprovalRequest approval) {
        AgentDecisionSession session = sessionRepository.findByCorrelationId(correlationId)
                .orElseThrow(() -> new SessionNotFoundException("Session not found: " + correlationId));

        session.setStatus(DecisionStatus.APPROVED);
        session.setApprovedBy(approval.getApprover());
        session.setUpdatedAt(Instant.now());

        AgentDecisionSession executed = executionAgent.executeWithSafeguard(session);
        AgentDecisionSession saved = sessionRepository.save(executed);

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

        session.setStatus(DecisionStatus.REJECTED_BY_HUMAN);
        session.setApprovedBy(rejection.getApprover());
        session.setUpdatedAt(Instant.now());
        AgentDecisionSession saved = sessionRepository.save(session);

        appendAudit(saved.getCorrelationId(), "HUMAN_IN_THE_LOOP", "ACTION_REJECTED",
                saved.getProposedAction(), "Rejected by " + rejection.getApprover() + ": " + rejection.getComment());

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
