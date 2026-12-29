package com.cloudoptima.agent.dto;

import com.cloudoptima.agent.model.AgentRole;
import java.time.Instant;
import java.util.Map;

/**
 * Protocole de communication inter-agents sur Kafka (Section 7.4).
 */
public class AgentInterMessage {
    private String correlationId;
    private AgentRole senderAgent;
    private Instant timestamp;
    private String proposal;
    private Map<String, Object> evidence;

    public AgentInterMessage() {}

    public static Builder builder() { return new Builder(); }

    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public AgentRole getSenderAgent() { return senderAgent; }
    public void setSenderAgent(AgentRole senderAgent) { this.senderAgent = senderAgent; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
    public String getProposal() { return proposal; }
    public void setProposal(String proposal) { this.proposal = proposal; }
    public Map<String, Object> getEvidence() { return evidence; }
    public void setEvidence(Map<String, Object> evidence) { this.evidence = evidence; }

    public static final class Builder {
        private final AgentInterMessage instance = new AgentInterMessage();

        public Builder correlationId(String correlationId) { instance.setCorrelationId(correlationId); return this; }
        public Builder senderAgent(AgentRole senderAgent) { instance.setSenderAgent(senderAgent); return this; }
        public Builder timestamp(Instant timestamp) { instance.setTimestamp(timestamp); return this; }
        public Builder proposal(String proposal) { instance.setProposal(proposal); return this; }
        public Builder evidence(Map<String, Object> evidence) { instance.setEvidence(evidence); return this; }
        public AgentInterMessage build() { return instance; }
    }
}
