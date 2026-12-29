package com.cloudoptima.ingestion.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "normalized_resource_records", indexes = {
        @Index(name = "idx_idempotency_key", columnList = "idempotencyKey", unique = true),
        @Index(name = "idx_provider_resource", columnList = "provider,externalResourceId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NormalizedResourceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String externalResourceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CloudProvider provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ResourceType resourceType;

    @Column(nullable = false)
    private String region;

    private String owner;
    private String teamTag;
    private String productTag;
    private String environmentTag;
    private String resourceState;

    @Column(nullable = false)
    private Double billingAmount;

    @Column(nullable = false)
    private String currency;

    private Double usageQuantity;
    private String usageUnit;
    private Double cpuUtilization;
    private Double memoryUtilization;
    private Double storageGb;
    private Double networkMbps;
    private Boolean attached;

    @Column(nullable = false, unique = true)
    private String idempotencyKey;

    private String checkpointToken;

    @Column(nullable = false)
    private Instant collectedAt;
}
