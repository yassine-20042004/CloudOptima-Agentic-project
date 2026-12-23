package com.cloudoptima.analytics.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/**
 * Score de gaspillage (Waste Score 0-100) calculé par ressource (EF-ANA-10 / CA-05).
 */
@Entity
@Table(name = "resource_waste_scores")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResourceWasteScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String resourceId;

    private String provider;
    private String resourceType;
    private String team;
    private String environment;
    private Double billingAmount;
    private Double cpuUtilization;
    private Double memoryUtilization;
    private Double cpuWasteScore;
    private Double memoryWasteScore;
    private Double orphanPenalty;
    private Double costRatioScore;
    private Double overallWasteScore;
    private Double estimatedMonthlyWaste;
    private String wasteLevel;
    private Boolean orphanResource;
    private String orphanCategory;
    private Instant evaluatedAt;
}
