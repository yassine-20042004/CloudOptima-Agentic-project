package com.cloudoptima.agent.controller;

import com.cloudoptima.agent.dto.AgentProposalRequest;
import com.cloudoptima.agent.dto.AnomalyDetectedEvent;
import com.cloudoptima.agent.dto.HumanApprovalRequest;
import com.cloudoptima.agent.dto.PolicyCreateRequest;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.FinOpsPolicy;
import com.cloudoptima.agent.model.ImmutableAuditLog;
import com.cloudoptima.agent.service.AgentOrchestratorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
public class AgentOrchestratorController {

    private final AgentOrchestratorService orchestratorService;

    @PostMapping("/propose")
    public ResponseEntity<AgentDecisionSession> submitProposal(@Valid @RequestBody AgentProposalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orchestratorService.submitManualProposal(request));
    }

    @PostMapping("/simulate")
    public ResponseEntity<AgentDecisionSession> simulateDryRun(@RequestBody AnomalyDetectedEvent anomaly) {
        return ResponseEntity.ok(orchestratorService.handleAnomaly(anomaly, true));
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
}
