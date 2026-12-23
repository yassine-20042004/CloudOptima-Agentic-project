package com.cloudoptima.analytics.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "cost_forecasts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CostForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String team;

    private Integer horizonHours;
    private String modelName;
    private Double predictedCost;
    private Double gbmComponent;
    private Double lstmComponent;
    private Double lowerBound;
    private Double upperBound;
    private Double mapePercent;
    private String evaluationMethod;
    private String forecastEngine;

    @Column(length = 4000)
    private String hourlyBreakdownJson;

    private Instant generatedAt;
}
