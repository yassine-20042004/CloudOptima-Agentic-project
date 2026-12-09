package com.cloudoptima.ingestion.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "ingestion_checkpoints")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngestionCheckpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CloudProvider provider;

    @Column(nullable = false, unique = true)
    private String accountId;

    private String lastCheckpointToken;
    private Long totalRecordsIngested;
    private Instant lastSuccessAt;
    private String status;
}
