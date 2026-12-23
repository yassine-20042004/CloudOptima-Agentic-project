package com.cloudoptima.analytics.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "anomaly_detections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnomalyDetection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String resourceId;

    @Column(nullable = false)
    private String provider;

    private String team;
    private String environment;
    private String anomalyType;
    private String algorithm;
    private Double anomalyScore;
    private Double isolationForestScore;
    private Double vaeScore;
    private Double expectedCost;
    private Double actualCost;
    private String severity;
    private Long detectionLatencyMs;
    private String detectionEngine;
    private Instant detectedAt;
}
