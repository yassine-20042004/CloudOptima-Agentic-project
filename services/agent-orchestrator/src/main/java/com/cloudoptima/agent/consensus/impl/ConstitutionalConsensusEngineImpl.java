package com.cloudoptima.agent.consensus.impl;

import com.cloudoptima.agent.consensus.ConsensusEngine;
import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.DecisionStatus;
import com.cloudoptima.agent.model.ExecutionMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

@Component
public class ConstitutionalConsensusEngineImpl implements ConsensusEngine {

    private final String constitutionalSecret;

    public ConstitutionalConsensusEngineImpl(
            @Value("${cloudoptima.security.constitutional-secret:CloudOptima-Constitutional-Key-2026}") String constitutionalSecret) {
        this.constitutionalSecret = constitutionalSecret;
    }

    @Override
    public String issueSignedApprovalToken(AgentDecisionSession session) {
        String payload = session.getCorrelationId() + "|" + session.getResourceId() + "|" + session.getProposedAction();
        return hmacSha256(payload);
    }

    @Override
    public boolean verifyConstitutionalConsensus(AgentDecisionSession session) {
        if (session.getApprovalToken() == null || session.getApprovalToken().isBlank()) {
            return false;
        }
        String expectedToken = issueSignedApprovalToken(session);
        if (!expectedToken.equals(session.getApprovalToken())) {
            return false;
        }

        if (session.getExecutionMode() == ExecutionMode.SUPERVISED) {
            return session.getStatus() == DecisionStatus.APPROVED
                    && session.getApprovedBy() != null
                    && !session.getApprovedBy().isBlank();
        }
        return session.getExecutionMode() == ExecutionMode.AUTONOMOUS
                && session.getBlastRadiusScore() != null
                && session.getBlastRadiusScore() < 40.0;
    }

    private String hmacSha256(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(constitutionalSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to compute HMAC signature", ex);
        }
    }
}
