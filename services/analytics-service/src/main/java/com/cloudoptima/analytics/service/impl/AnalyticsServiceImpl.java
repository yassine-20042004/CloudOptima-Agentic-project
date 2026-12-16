package com.cloudoptima.analytics.service.impl;

import com.cloudoptima.analytics.detector.AnomalyDetector;
import com.cloudoptima.analytics.dto.AnomalyDetectedEvent;
import com.cloudoptima.analytics.dto.ForecastBatchCommand;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.forecaster.CostForecaster;
import com.cloudoptima.analytics.messaging.AnalyticsKafkaProducer;
import com.cloudoptima.analytics.messaging.AnalyticsRabbitProducer;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.recommender.RightsizingRecommender;
import com.cloudoptima.analytics.repository.AnomalyDetectionRepository;
import com.cloudoptima.analytics.repository.CostForecastRepository;
import com.cloudoptima.analytics.repository.RightsizingRecommendationRepository;
import com.cloudoptima.analytics.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {

    private final AnomalyDetector anomalyDetector;
    private final CostForecaster costForecaster;
    private final RightsizingRecommender rightsizingRecommender;
    private final AnomalyDetectionRepository anomalyRepository;
    private final CostForecastRepository forecastRepository;
    private final RightsizingRecommendationRepository recommendationRepository;
    private final AnalyticsKafkaProducer kafkaProducer;
    private final AnalyticsRabbitProducer rabbitProducer;

    @Override
    @Transactional
    public Map<String, Object> analyzeNormalizedEvent(NormalizedCostEvent event) {
        Optional<AnomalyDetection> anomalyOpt = anomalyDetector.detect(event)
                .map(anomalyRepository::save);
        Optional<RightsizingRecommendation> recOpt = rightsizingRecommender.evaluate(event)
                .map(recommendationRepository::save);

        if (anomalyOpt.isPresent()) {
            AnomalyDetection anomaly = anomalyOpt.get();
            String recommendedAction = recOpt.map(RightsizingRecommendation::getRecommendedAction).orElse("INVESTIGATE");
            double savings = recOpt.map(RightsizingRecommendation::getEstimatedMonthlySavings).orElse(0.0);

            kafkaProducer.publishAnomalyDetected(AnomalyDetectedEvent.builder()
                    .correlationId(UUID.randomUUID().toString())
                    .resourceId(anomaly.getResourceId())
                    .provider(anomaly.getProvider())
                    .resourceType(event.getResourceType())
                    .team(anomaly.getTeam())
                    .environment(anomaly.getEnvironment())
                    .anomalyType(anomaly.getAnomalyType())
                    .anomalyScore(anomaly.getAnomalyScore())
                    .actualCost(anomaly.getActualCost())
                    .expectedCost(anomaly.getExpectedCost())
                    .estimatedMonthlySavings(savings)
                    .recommendedAction(recommendedAction)
                    .severity(anomaly.getSeverity())
                    .detectedAt(anomaly.getDetectedAt())
                    .build());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resourceId", event.getExternalResourceId());
        result.put("anomalyDetected", anomalyOpt.isPresent());
        result.put("anomaly", anomalyOpt.orElse(null));
        result.put("recommendationGenerated", recOpt.isPresent());
        result.put("recommendation", recOpt.orElse(null));
        return result;
    }

    @Override
    @Transactional
    public CostForecast generateForecast24h(String team, List<Double> historicalDailyCosts) {
        CostForecast forecast = costForecaster.forecast24h(team, historicalDailyCosts);
        return forecastRepository.save(forecast);
    }

    @Override
    public void triggerAsyncForecastBatch(String team, List<Double> historicalDailyCosts) {
        rabbitProducer.enqueueForecastBatch(ForecastBatchCommand.builder()
                .batchId(UUID.randomUUID().toString())
                .team(team)
                .historicalDailyCosts(historicalDailyCosts)
                .build());
    }

    @Override
    public List<AnomalyDetection> getAllAnomalies() {
        return anomalyRepository.findAll();
    }

    @Override
    public List<CostForecast> getAllForecasts() {
        return forecastRepository.findAll();
    }

    @Override
    public List<RightsizingRecommendation> getAllRecommendations() {
        return recommendationRepository.findAll();
    }

    @Override
    public List<RightsizingRecommendation> getOrphanResources() {
        return recommendationRepository.findByOrphanResourceTrue();
    }
}
