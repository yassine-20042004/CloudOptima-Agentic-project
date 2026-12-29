package com.cloudoptima.agent.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Journal d'audit immuable (append-only) chaîné par hachage SHA-256 (EF-AGC-08).
 */
@Entity
@Table(name = "immutable_audit_logs")
public class ImmutableAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String correlationId;

    @Column(nullable = false)
    private String actorAgent;

    @Column(nullable = false)
    private String eventType;

    @Column(nullable = false)
    private String action;

    private String previousHash;

    @Column(nullable = false)
    private String entryHash;

    @Column(length = 1000)
    private String payloadSummary;

    @Column(nullable = false)
    private Instant timestamp;

    public ImmutableAuditLog() {}

    public static Builder builder() {
        return new Builder();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getActorAgent() { return actorAgent; }
    public void setActorAgent(String actorAgent) { this.actorAgent = actorAgent; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getPreviousHash() { return previousHash; }
    public void setPreviousHash(String previousHash) { this.previousHash = previousHash; }
    public String getEntryHash() { return entryHash; }
    public void setEntryHash(String entryHash) { this.entryHash = entryHash; }
    public String getPayloadSummary() { return payloadSummary; }
    public void setPayloadSummary(String payloadSummary) { this.payloadSummary = payloadSummary; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public static final class Builder {
        private final ImmutableAuditLog instance = new ImmutableAuditLog();

        public Builder id(Long id) { instance.setId(id); return this; }
        public Builder correlationId(String correlationId) { instance.setCorrelationId(correlationId); return this; }
        public Builder actorAgent(String actorAgent) { instance.setActorAgent(actorAgent); return this; }
        public Builder eventType(String eventType) { instance.setEventType(eventType); return this; }
        public Builder action(String action) { instance.setAction(action); return this; }
        public Builder previousHash(String previousHash) { instance.setPreviousHash(previousHash); return this; }
        public Builder entryHash(String entryHash) { instance.setEntryHash(entryHash); return this; }
        public Builder payloadSummary(String payloadSummary) { instance.setPayloadSummary(payloadSummary); return this; }
        public Builder timestamp(Instant timestamp) { instance.setTimestamp(timestamp); return this; }
        public ImmutableAuditLog build() { return instance; }
    }
}
