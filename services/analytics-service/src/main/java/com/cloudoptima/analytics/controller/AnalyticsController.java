package com.cloudoptima.analytics.controller;

import com.cloudoptima.analytics.dto.ForecastRequest;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @PostMapping("/analyze")
    public ResponseEntity<Map<String, Object>> analyze(@RequestBody NormalizedCostEvent event) {
        return ResponseEntity.ok(analyticsService.analyzeNormalizedEvent(event));
    }

    @GetMapping("/anomalies")
    public ResponseEntity<List<AnomalyDetection>> getAnomalies() {
        return ResponseEntity.ok(analyticsService.getAllAnomalies());
    }

    @PostMapping("/forecast/{team}")
    public ResponseEntity<CostForecast> forecast24h(
            @PathVariable String team,
            @RequestBody(required = false) ForecastRequest request) {
        List<Double> history = request != null ? request.getHistoricalDailyCosts() : null;
        return ResponseEntity.ok(analyticsService.generateForecast24h(team, history));
    }

    @PostMapping("/batch/forecast/{team}")
    public ResponseEntity<Map<String, String>> triggerAsyncForecast(
            @PathVariable String team,
            @RequestBody(required = false) ForecastRequest request) {
        List<Double> history = request != null ? request.getHistoricalDailyCosts() : null;
        analyticsService.triggerAsyncForecastBatch(team, history);
        return ResponseEntity.accepted().body(Map.of(
                "status", "QUEUED_IN_RABBITMQ",
                "team", team
        ));
    }

    @GetMapping("/forecasts")
    public ResponseEntity<List<CostForecast>> getForecasts() {
        return ResponseEntity.ok(analyticsService.getAllForecasts());
    }

    @GetMapping("/recommendations")
    public ResponseEntity<List<RightsizingRecommendation>> getRecommendations() {
        return ResponseEntity.ok(analyticsService.getAllRecommendations());
    }

    @GetMapping("/orphans")
    public ResponseEntity<List<RightsizingRecommendation>> getOrphans() {
        return ResponseEntity.ok(analyticsService.getOrphanResources());
    }
}
