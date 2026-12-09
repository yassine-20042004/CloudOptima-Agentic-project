package com.cloudoptima.agent.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/**
 * Journal d'audit immuable (append-only) chaîné par hachage SHA-256 (EF-AGC-08).
 */
@Entity
@Table(name = "immutable_audit_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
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
}
