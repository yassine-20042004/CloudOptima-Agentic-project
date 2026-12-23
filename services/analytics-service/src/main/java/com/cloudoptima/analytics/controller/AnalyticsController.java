package com.cloudoptima.analytics.controller;

import com.cloudoptima.analytics.dto.ForecastRequest;
import com.cloudoptima.analytics.dto.ModelEvaluationReport;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.dto.TeamWasteScoreDto;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.ResourceWasteScore;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
@Tag(name = "Analytics & ML Forecasting (EF-ANA)",
        description = "Détection d'anomalies (Isolation Forest / VAE), prévision 24h (GBM-LSTM), ressources orphelines, waste score et rightsizing")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @Operation(summary = "Analyser un événement cloud normalisé (IF + VAE + Waste Score + Rightsizing)")
    @PostMapping("/analyze")
    public ResponseEntity<Map<String, Object>> analyze(@RequestBody NormalizedCostEvent event) {
        return ResponseEntity.ok(analyticsService.analyzeNormalizedEvent(event));
    }

    @Operation(summary = "Analyser un lot d'événements cloud normalisés")
    @PostMapping("/analyze/batch")
    public ResponseEntity<List<Map<String, Object>>> analyzeBatch(@RequestBody List<NormalizedCostEvent> events) {
        return ResponseEntity.ok(analyticsService.analyzeBatch(events));
    }

    @Operation(summary = "Lister les anomalies détectées (filtres optionnels: severity, team, algorithm)")
    @GetMapping("/anomalies")
    public ResponseEntity<List<AnomalyDetection>> getAnomalies(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String algorithm) {
        if (severity != null || team != null || algorithm != null) {
            return ResponseEntity.ok(analyticsService.getFilteredAnomalies(severity, team, algorithm));
        }
        return ResponseEntity.ok(analyticsService.getAllAnomalies());
    }

    @Operation(summary = "Générer une prévision de coûts 24h avec le modèle hybride GBM-LSTM (EF-ANA-02)")
    @PostMapping("/forecast/{team}")
    public ResponseEntity<CostForecast> forecast24h(
            @PathVariable String team,
            @RequestBody(required = false) ForecastRequest request) {
        List<Double> history = request != null ? request.getHistoricalDailyCosts() : null;
        return ResponseEntity.ok(analyticsService.generateForecast24h(team, history));
    }

    @Operation(summary = "Mettre en file RabbitMQ une prévision 24h asynchrone")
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

    @Operation(summary = "Lister les prévisions de coûts 24h générées")
    @GetMapping("/forecasts")
    public ResponseEntity<List<CostForecast>> getForecasts(@RequestParam(required = false) String team) {
        if (team != null && !team.isBlank()) {
            return ResponseEntity.ok(analyticsService.getForecastsByTeam(team));
        }
        return ResponseEntity.ok(analyticsService.getAllForecasts());
    }

    @Operation(summary = "Lister les recommandations de rightsizing (EF-ANA-05)")
    @GetMapping("/recommendations")
    public ResponseEntity<List<RightsizingRecommendation>> getRecommendations(
            @RequestParam(required = false) String team,
            @RequestParam(required = false) String riskLevel) {
        if (team != null || riskLevel != null) {
            return ResponseEntity.ok(analyticsService.getFilteredRecommendations(team, riskLevel));
        }
        return ResponseEntity.ok(analyticsService.getAllRecommendations());
    }

    @Operation(summary = "Lister les ressources orphelines détectées (4 catégories EF-ANA-03)")
    @GetMapping("/orphans")
    public ResponseEntity<List<RightsizingRecommendation>> getOrphans(
            @RequestParam(required = false) String category) {
        if (category != null && !category.isBlank()) {
            return ResponseEntity.ok(analyticsService.getOrphanResourcesByCategory(category));
        }
        return ResponseEntity.ok(analyticsService.getOrphanResources());
    }

    @Operation(summary = "Lister les scores de gaspillage par ressource (EF-ANA-10 / CA-05)")
    @GetMapping("/waste-scores")
    public ResponseEntity<List<ResourceWasteScore>> getWasteScores() {
        return ResponseEntity.ok(analyticsService.getAllWasteScores());
    }

    @Operation(summary = "Lister les scores de gaspillage agrégés par équipe (EF-ANA-10 / CA-05)")
    @GetMapping("/waste-scores/teams")
    public ResponseEntity<List<TeamWasteScoreDto>> getTeamWasteScores() {
        return ResponseEntity.ok(analyticsService.getTeamWasteScores());
    }

    @Operation(summary = "Consulter le score de gaspillage agrégé pour une équipe donnée")
    @GetMapping("/waste-scores/teams/{team}")
    public ResponseEntity<TeamWasteScoreDto> getTeamWasteScore(@PathVariable String team) {
        return ResponseEntity.ok(analyticsService.getTeamWasteScore(team));
    }

    @Operation(summary = "Rapport d'évaluation ML : précision IF/VAE (CA-03 > 90%) et MAPE GBM-LSTM (CA-04 <= 15%)")
    @GetMapping("/metrics/models")
    public ResponseEntity<ModelEvaluationReport> getModelMetrics() {
        return ResponseEntity.ok(analyticsService.getModelEvaluationReport());
    }

    @Operation(summary = "Synthèse KPI analytique pour le tableau de bord FinOps")
    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        return ResponseEntity.ok(analyticsService.getAnalyticsSummary());
    }
}
