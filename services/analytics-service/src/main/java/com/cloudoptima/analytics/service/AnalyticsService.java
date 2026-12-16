package com.cloudoptima.analytics.service;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.RightsizingRecommendation;

import java.util.List;
import java.util.Map;

/**
 * Interface principale du microservice d'analyse, détection d'anomalies et prévision (EF-ANA).
 */
public interface AnalyticsService {

    Map<String, Object> analyzeNormalizedEvent(NormalizedCostEvent event);

    CostForecast generateForecast24h(String team, List<Double> historicalDailyCosts);

    void triggerAsyncForecastBatch(String team, List<Double> historicalDailyCosts);

    List<AnomalyDetection> getAllAnomalies();

    List<CostForecast> getAllForecasts();

    List<RightsizingRecommendation> getAllRecommendations();

    List<RightsizingRecommendation> getOrphanResources();
}
