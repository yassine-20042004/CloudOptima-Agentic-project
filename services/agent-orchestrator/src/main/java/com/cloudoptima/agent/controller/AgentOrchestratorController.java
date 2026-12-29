package com.cloudoptima.agent.controller;

import com.cloudoptima.agent.dto.*;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.CommitteeDiscussionMessage;
import com.cloudoptima.agent.model.FinOpsPolicy;
import com.cloudoptima.agent.model.ImmutableAuditLog;
import com.cloudoptima.agent.service.AgentOrchestratorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/agent")
public class AgentOrchestratorController {

    private final AgentOrchestratorService orchestratorService;

    public AgentOrchestratorController(AgentOrchestratorService orchestratorService) {
        this.orchestratorService = orchestratorService;
    }

    @PostMapping("/propose")
    public ResponseEntity<AgentDecisionSession> submitProposal(@Valid @RequestBody AgentProposalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orchestratorService.submitManualProposal(request));
    }

    @PostMapping("/simulate")
    public ResponseEntity<AgentDecisionSession> simulateDryRun(@RequestBody AnomalyDetectedEvent anomaly) {
        return ResponseEntity.ok(orchestratorService.handleAnomaly(anomaly, true));
    }

    @PostMapping("/committee/convene")
    public ResponseEntity<CommitteeSessionResponse> conveneCommittee(@Valid @RequestBody CostSituationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orchestratorService.conveneCommittee(request));
    }

    @PostMapping("/committee/demo")
    public ResponseEntity<CommitteeSessionResponse> conveneDemoCommittee() {
        return ResponseEntity.status(HttpStatus.CREATED).body(orchestratorService.conveneDemoCommittee());
    }

    @GetMapping("/committee/sessions/{correlationId}")
    public ResponseEntity<CommitteeSessionResponse> getCommitteeSession(@PathVariable String correlationId) {
        return ResponseEntity.ok(orchestratorService.getCommitteeSession(correlationId));
    }

    @GetMapping("/committee/sessions/{correlationId}/discussion")
    public ResponseEntity<List<CommitteeDiscussionMessage>> getSessionDiscussion(@PathVariable String correlationId) {
        return ResponseEntity.ok(orchestratorService.getSessionDiscussion(correlationId));
    }

    @PostMapping("/committee/sessions/{correlationId}/comment")
    public ResponseEntity<CommitteeDiscussionMessage> addCommitteeComment(
            @PathVariable String correlationId,
            @Valid @RequestBody CommitteeCommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orchestratorService.addCommitteeComment(correlationId, request));
    }

    @PostMapping("/sessions/{correlationId}/approve")
    public ResponseEntity<AgentDecisionSession> approveSession(
            @PathVariable String correlationId,
            @Valid @RequestBody HumanApprovalRequest request) {
        return ResponseEntity.ok(orchestratorService.approveAndExecute(correlationId, request));
    }

    @PostMapping("/sessions/{correlationId}/reject")
    public ResponseEntity<AgentDecisionSession> rejectSession(
            @PathVariable String correlationId,
            @Valid @RequestBody HumanApprovalRequest request) {
        return ResponseEntity.ok(orchestratorService.rejectSession(correlationId, request));
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<AgentDecisionSession>> getSessions() {
        return ResponseEntity.ok(orchestratorService.getAllSessions());
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<List<ImmutableAuditLog>> getAuditLogs() {
        return ResponseEntity.ok(orchestratorService.getAuditLogs());
    }

    @PostMapping("/policies")
    public ResponseEntity<FinOpsPolicy> createPolicy(@Valid @RequestBody PolicyCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orchestratorService.createPolicy(request));
    }

    @GetMapping("/policies")
    public ResponseEntity<List<FinOpsPolicy>> getPolicies() {
        return ResponseEntity.ok(orchestratorService.getAllPolicies());
    }

    @DeleteMapping("/policies/{id}")
    public ResponseEntity<Void> deletePolicy(@PathVariable Long id) {
        orchestratorService.deletePolicy(id);
        return ResponseEntity.noContent().build();
    }
}
