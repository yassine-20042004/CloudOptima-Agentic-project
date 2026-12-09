package com.cloudoptima.analytics.dto;

import lombok.*;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnomalyDetectedEvent {
    private String correlationId;
    private String resourceId;
    private String provider;
    private String resourceType;
    private String team;
    private String environment;
    private String anomalyType;
    private Double anomalyScore;
    private Double actualCost;
    private Double expectedCost;
    private Double estimatedMonthlySavings;
    private String recommendedAction;
    private String severity;
    private Instant detectedAt;
}
