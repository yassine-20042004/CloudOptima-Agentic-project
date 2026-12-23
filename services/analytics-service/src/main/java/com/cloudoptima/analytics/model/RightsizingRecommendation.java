package com.cloudoptima.analytics.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "rightsizing_recommendations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RightsizingRecommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String resourceId;

    private String provider;
    private String resourceType;
    private String team;
    private String environment;
    private String currentSpec;
    private String recommendedSpec;
    private String recommendedAction;
    private Double estimatedMonthlySavings;
    private String riskLevel;
    private Double wasteScore;
    private Double confidenceScore;
    private Boolean orphanResource;
    private String orphanCategory;
    private String orphanReason;
    private Instant createdAt;
}
