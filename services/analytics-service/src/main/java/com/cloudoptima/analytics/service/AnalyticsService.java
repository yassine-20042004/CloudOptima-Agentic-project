package com.cloudoptima.analytics.service;

import com.cloudoptima.analytics.dto.ModelEvaluationReport;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.dto.TeamWasteScoreDto;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.ResourceWasteScore;
import com.cloudoptima.analytics.model.RightsizingRecommendation;

import java.util.List;
import java.util.Map;

/**
 * Interface principale du microservice d'analyse, détection d'anomalies et prévision (EF-ANA).
 */
public interface AnalyticsService {

    Map<String, Object> analyzeNormalizedEvent(NormalizedCostEvent event);

    List<Map<String, Object>> analyzeBatch(List<NormalizedCostEvent> events);

    CostForecast generateForecast24h(String team, List<Double> historicalDailyCosts);

    void triggerAsyncForecastBatch(String team, List<Double> historicalDailyCosts);

    List<AnomalyDetection> getAllAnomalies();

    List<AnomalyDetection> getFilteredAnomalies(String severity, String team, String algorithm);

    List<CostForecast> getAllForecasts();

    List<CostForecast> getForecastsByTeam(String team);

    List<RightsizingRecommendation> getAllRecommendations();

    List<RightsizingRecommendation> getFilteredRecommendations(String team, String riskLevel);

    List<RightsizingRecommendation> getOrphanResources();

    List<RightsizingRecommendation> getOrphanResourcesByCategory(String category);

    List<ResourceWasteScore> getAllWasteScores();

    List<TeamWasteScoreDto> getTeamWasteScores();

    TeamWasteScoreDto getTeamWasteScore(String team);

    ModelEvaluationReport getModelEvaluationReport();

    Map<String, Object> getAnalyticsSummary();
}
