package com.cloudoptima.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextBeforeModesTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;
import org.springframework.test.context.transaction.TransactionalTestExecutionListener;
import org.springframework.test.context.web.ServletTestExecutionListener;

import static org.junit.jupiter.api.Assertions.*;

@TestExecutionListeners(
        listeners = {
                ServletTestExecutionListener.class,
                DirtiesContextBeforeModesTestExecutionListener.class,
                DependencyInjectionTestExecutionListener.class,
                DirtiesContextTestExecutionListener.class,
                TransactionalTestExecutionListener.class
        },
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS
)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "spring.kafka.listener.auto-startup=false",
                "spring.rabbitmq.listener.simple.auto-startup=false",
                "cloudoptima.kafka.enabled=false",
                "cloudoptima.rabbitmq.enabled=false",
                "management.health.rabbit.enabled=false"
        }
)
class CommitteeOrchestrationIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullCommitteeLifecycleShouldDiscussApproveAndChainAuditHashes() throws Exception {
        // 1. Convene demo committee
        ResponseEntity<String> conveneRes = restTemplate.postForEntity("/api/agent/committee/demo", null, String.class);
        assertEquals(HttpStatus.CREATED, conveneRes.getStatusCode());

        JsonNode root = objectMapper.readTree(conveneRes.getBody());
        assertEquals("AWAITING_HUMAN_APPROVAL", root.get("session").get("status").asText());
        assertEquals(4, root.get("discussion").size());
        String correlationId = root.get("session").get("correlationId").asText();
        assertNotNull(correlationId);

        // 2. Add operator discussion comment
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> commentRes = restTemplate.postForEntity(
                "/api/agent/committee/sessions/" + correlationId + "/comment",
                new HttpEntity<>("""
                        {
                          "author": "sre.lead",
                          "roleTitle": "SRE On-Call",
                          "argument": "Confirmed staging GPU cluster has no active training jobs.",
                          "stance": "APPROVE",
                          "proposedCondition": "Keep snapshot for 7 days"
                        }
                        """, headers),
                String.class
        );
        assertEquals(HttpStatus.CREATED, commentRes.getStatusCode());
        assertEquals(5, objectMapper.readTree(commentRes.getBody()).get("roundNumber").asInt());

        // 3. Approve and execute
        ResponseEntity<String> approveRes = restTemplate.postForEntity(
                "/api/agent/sessions/" + correlationId + "/approve",
                new HttpEntity<>("""
                        {
                          "approver": "finops.lead@cloudoptima.io",
                          "comment": "Approved in committee review"
                        }
                        """, headers),
                String.class
        );
        assertEquals(HttpStatus.OK, approveRes.getStatusCode());
        JsonNode approvedNode = objectMapper.readTree(approveRes.getBody());
        assertEquals("EXECUTED", approvedNode.get("status").asText());
        assertFalse(approvedNode.get("snapshotBackupId").asText().isBlank());

        // 4. Verify discussion now has 6 entries and audit logs are hash-chained
        ResponseEntity<String> sessionRes = restTemplate.getForEntity(
                "/api/agent/committee/sessions/" + correlationId,
                String.class
        );
        assertEquals(HttpStatus.OK, sessionRes.getStatusCode());
        JsonNode sessionBody = objectMapper.readTree(sessionRes.getBody());
        assertEquals(6, sessionBody.get("discussion").size());

        JsonNode auditTrail = sessionBody.get("auditTrail");
        assertTrue(auditTrail.size() >= 3);
        for (int i = 1; i < auditTrail.size(); i++) {
            String prevEntryHash = auditTrail.get(i - 1).get("entryHash").asText();
            String currentPrevHash = auditTrail.get(i).get("previousHash").asText();
            assertEquals(prevEntryHash, currentPrevHash);
        }
    }

    @Test
    void autonomousLowRiskDevActionShouldAutoExecuteAndProdDestructiveShouldBeVetoed() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        // Low risk dev optimization in AUTONOMOUS mode
        ResponseEntity<String> devRes = restTemplate.postForEntity(
                "/api/agent/committee/convene",
                new HttpEntity<>("""
                        {
                          "resourceId": "vol-dev-orphan-99",
                          "provider": "AWS",
                          "resourceType": "STORAGE_DISK",
                          "team": "data-platform",
                          "environment": "dev",
                          "actualCost": 120.0,
                          "expectedCost": 0.0,
                          "estimatedMonthlySavings": 120.0,
                          "anomalyType": "ORPHAN_RESOURCE",
                          "recommendedAction": "TERMINATE_ORPHAN",
                          "executionMode": "AUTONOMOUS"
                        }
                        """, headers),
                String.class
        );
        assertEquals(HttpStatus.CREATED, devRes.getStatusCode());
        JsonNode devNode = objectMapper.readTree(devRes.getBody());
        assertEquals("EXECUTED", devNode.get("session").get("status").asText());
        assertFalse(devNode.get("session").get("snapshotBackupId").asText().isBlank());

        // Destructive action in prod should be vetoed by seeded prod-constitutional-guardrail
        ResponseEntity<String> prodRes = restTemplate.postForEntity(
                "/api/agent/committee/convene",
                new HttpEntity<>("""
                        {
                          "resourceId": "db-prod-core-01",
                          "provider": "AZURE",
                          "resourceType": "DATABASE",
                          "team": "erp-core",
                          "environment": "prod",
                          "actualCost": 1800.0,
                          "recommendedAction": "TERMINATE_DATABASE",
                          "executionMode": "SUPERVISED"
                        }
                        """, headers),
                String.class
        );
        assertEquals(HttpStatus.CREATED, prodRes.getStatusCode());
        JsonNode prodNode = objectMapper.readTree(prodRes.getBody());
        assertEquals("REJECTED_BY_POLICY", prodNode.get("session").get("status").asText());
        assertEquals("VETOED_BY_POLICY", prodNode.get("session").get("committeeConsensus").asText());
    }
}
