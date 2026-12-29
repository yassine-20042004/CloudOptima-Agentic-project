package com.cloudoptima.agent.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Message structuré d'une délibération du Comité d'Agents FinOps.
 */
@Entity
@Table(name = "committee_discussion_messages", indexes = {
        @Index(name = "idx_committee_corr_id", columnList = "correlationId")
})
public class CommitteeDiscussionMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String correlationId;

    @Column(nullable = false)
    private Integer roundNumber;

    @Column(nullable = false)
    private String speakerAgent;

    @Column(nullable = false)
    private String speakerTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VoteType stance;

    @Column(nullable = false, length = 1500)
    private String argument;

    @Column(length = 500)
    private String proposedCondition;

    private Double confidenceScore;

    @Column(nullable = false)
    private Instant timestamp;

    public CommitteeDiscussionMessage() {}

    public static Builder builder() {
        return new Builder();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public Integer getRoundNumber() { return roundNumber; }
    public void setRoundNumber(Integer roundNumber) { this.roundNumber = roundNumber; }
    public String getSpeakerAgent() { return speakerAgent; }
    public void setSpeakerAgent(String speakerAgent) { this.speakerAgent = speakerAgent; }
    public String getSpeakerTitle() { return speakerTitle; }
    public void setSpeakerTitle(String speakerTitle) { this.speakerTitle = speakerTitle; }
    public VoteType getStance() { return stance; }
    public void setStance(VoteType stance) { this.stance = stance; }
    public String getArgument() { return argument; }
    public void setArgument(String argument) { this.argument = argument; }
    public String getProposedCondition() { return proposedCondition; }
    public void setProposedCondition(String proposedCondition) { this.proposedCondition = proposedCondition; }
    public Double getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(Double confidenceScore) { this.confidenceScore = confidenceScore; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public static final class Builder {
        private final CommitteeDiscussionMessage instance = new CommitteeDiscussionMessage();

        public Builder id(Long id) { instance.setId(id); return this; }
        public Builder correlationId(String correlationId) { instance.setCorrelationId(correlationId); return this; }
        public Builder roundNumber(Integer roundNumber) { instance.setRoundNumber(roundNumber); return this; }
        public Builder speakerAgent(String speakerAgent) { instance.setSpeakerAgent(speakerAgent); return this; }
        public Builder speakerTitle(String speakerTitle) { instance.setSpeakerTitle(speakerTitle); return this; }
        public Builder stance(VoteType stance) { instance.setStance(stance); return this; }
        public Builder argument(String argument) { instance.setArgument(argument); return this; }
        public Builder proposedCondition(String proposedCondition) { instance.setProposedCondition(proposedCondition); return this; }
        public Builder confidenceScore(Double confidenceScore) { instance.setConfidenceScore(confidenceScore); return this; }
        public Builder timestamp(Instant timestamp) { instance.setTimestamp(timestamp); return this; }
        public CommitteeDiscussionMessage build() { return instance; }
    }
}
