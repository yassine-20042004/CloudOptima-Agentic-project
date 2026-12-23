package com.cloudoptima.ingestion.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "ingestion_collection_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngestionCollectionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant collectedAt;

    @Column(nullable = false)
    private String provider;

    private String accountId;

    @Column(nullable = false)
    private Integer resourceCount;

    @Column(nullable = false)
    private String status;

    @Column(length = 1000)
    private String errorMessage;
}
