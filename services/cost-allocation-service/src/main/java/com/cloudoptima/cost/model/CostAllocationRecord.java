package com.cloudoptima.cost.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "cost_allocations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CostAllocationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String resourceId;

    @Column(nullable = false)
    private String provider;

    private String resourceType;
    private String team;
    private String product;
    private String environment;
    private String costCenter;

    @Column(nullable = false)
    private Double rawCost;

    @Column(nullable = false)
    private Double allocatedCost;

    private String currency;
    private String allocationRule;
    private Double wasteScore;
    private Double taggingConfidence;
    private Boolean untaggedFallback;
    private String billingPeriod;
    private Instant allocatedAt;
}
