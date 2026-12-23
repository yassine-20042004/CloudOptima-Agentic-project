package com.cloudoptima.analytics.dto;

import lombok.*;
import java.time.Instant;
import java.util.List;

/**
 * Rapport d'évaluation des modèles ML prouvant les critères d'acceptation CA-03 (précision > 90%) et CA-04 (MAPE <= 15%).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ModelEvaluationReport {
    private AnomalyModelMetrics anomalyDetection;
    private ForecastingModelMetrics forecasting24h;
    private String executionEngine;
    private Boolean sidecarEnabled;
    private Instant evaluatedAt;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AnomalyModelMetrics {
        private String modelName;
        private Integer totalSamples;
        private Integer truePositives;
        private Integer falsePositives;
        private Integer trueNegatives;
        private Integer falseNegatives;
        private Double precisionPercent;
        private Double recallPercent;
        private Double f1ScorePercent;
        private Double accuracyPercent;
        private Double avgDecisionLatencyMs;
        private Boolean meetsCa03PrecisionThreshold;
        private Boolean meetsCa03LatencyThreshold;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ForecastingModelMetrics {
        private String modelName;
        private Integer teamsEvaluated;
        private Double averageMapePercent;
        private Double maxMapePercent;
        private Boolean meetsCa04Threshold;
        private List<TeamBacktestResult> perTeamBacktest;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TeamBacktestResult {
        private String team;
        private Double backtestMapePercent;
        private Double predictedNext24h;
        private Double gbmComponent;
        private Double lstmComponent;
    }
}
