package com.cloudoptima.analytics;

import com.cloudoptima.analytics.controller.AnalyticsController;
import com.cloudoptima.analytics.detector.impl.HybridIsolationForestVaeDetectorImpl;
import com.cloudoptima.analytics.dto.ModelEvaluationReport;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.dto.TeamWasteScoreDto;
import com.cloudoptima.analytics.forecaster.impl.HybridGbmLstmForecasterImpl;
import com.cloudoptima.analytics.messaging.AnalyticsKafkaProducer;
import com.cloudoptima.analytics.messaging.AnalyticsRabbitProducer;
import com.cloudoptima.analytics.ml.SidecarMlClient;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.ResourceWasteScore;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.recommender.WasteScoreCalculator;
import com.cloudoptima.analytics.recommender.impl.RightsizingRecommenderImpl;
import com.cloudoptima.analytics.repository.AnomalyDetectionRepository;
import com.cloudoptima.analytics.repository.CostForecastRepository;
import com.cloudoptima.analytics.repository.ResourceWasteScoreRepository;
import com.cloudoptima.analytics.repository.RightsizingRecommendationRepository;
import com.cloudoptima.analytics.service.ModelEvaluationService;
import com.cloudoptima.analytics.service.impl.AnalyticsServiceImpl;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnalyticsServiceAndControllerTest {

    private AnomalyDetectionRepository anomalyRepo;
    private CostForecastRepository forecastRepo;
    private RightsizingRecommendationRepository recRepo;
    private ResourceWasteScoreRepository wasteRepo;
    private AnalyticsKafkaProducer kafkaProducer;
    private AnalyticsRabbitProducer rabbitProducer;
    private AnalyticsServiceImpl service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        anomalyRepo = mock(AnomalyDetectionRepository.class);
        forecastRepo = mock(CostForecastRepository.class);
        recRepo = mock(RightsizingRecommendationRepository.class);
        wasteRepo = mock(ResourceWasteScoreRepository.class);
        kafkaProducer = mock(AnalyticsKafkaProducer.class);
        rabbitProducer = mock(AnalyticsRabbitProducer.class);

        when(anomalyRepo.save(any(AnomalyDetection.class))).thenAnswer(i -> i.getArgument(0));
        when(forecastRepo.save(any(CostForecast.class))).thenAnswer(i -> i.getArgument(0));
        when(recRepo.save(any(RightsizingRecommendation.class))).thenAnswer(i -> i.getArgument(0));
        when(wasteRepo.save(any(ResourceWasteScore.class))).thenAnswer(i -> i.getArgument(0));

        SidecarMlClient sidecar = new SidecarMlClient(false, "http://localhost:8095", 200);
        HybridIsolationForestVaeDetectorImpl detector = new HybridIsolationForestVaeDetectorImpl(sidecar);
        HybridGbmLstmForecasterImpl forecaster = new HybridGbmLstmForecasterImpl(sidecar);
        WasteScoreCalculator wasteCalc = new WasteScoreCalculator();
        RightsizingRecommenderImpl rec = new RightsizingRecommenderImpl(wasteCalc);
        ModelEvaluationService eval = new ModelEvaluationService(detector, forecaster, sidecar);

        service = new AnalyticsServiceImpl(
                detector, forecaster, rec, wasteCalc,
                anomalyRepo, forecastRepo, recRepo, wasteRepo,
                kafkaProducer, rabbitProducer, eval, new SimpleMeterRegistry()
        );
        mockMvc = MockMvcBuilders.standaloneSetup(new AnalyticsController(service)).build();
    }

    @Test
    void serviceShouldAnalyzePublishKafkaAndAggregateTeamWaste() {
        NormalizedCostEvent gpu = NormalizedCostEvent.builder()
                .externalResourceId("gpu-99").provider("AWS").resourceType("GPU_INSTANCE")
                .billingAmount(3890.0).cpuUtilization(2.0).memoryUtilization(5.0)
                .attached(true).resourceState("running").teamTag("ai-labs").environmentTag("prod").build();

        Map<String, Object> result = service.analyzeNormalizedEvent(gpu);
        assertEquals(Boolean.TRUE, result.get("anomalyDetected"));
        assertEquals(Boolean.TRUE, result.get("recommendationGenerated"));
        verify(kafkaProducer, times(1)).publishAnomalyDetected(any());

        service.triggerAsyncForecastBatch("ai-labs", List.of(1000.0, 1050.0));
        verify(rabbitProducer, times(1)).enqueueForecastBatch(any());

        ResourceWasteScore ws1 = ResourceWasteScore.builder()
                .resourceId("r1").team("ai-labs").billingAmount(3000.0)
                .estimatedMonthlyWaste(2000.0).overallWasteScore(90.0).orphanResource(false).build();
        ResourceWasteScore ws2 = ResourceWasteScore.builder()
                .resourceId("r2").team("ai-labs").billingAmount(200.0)
                .estimatedMonthlyWaste(200.0).overallWasteScore(95.0).orphanResource(true).build();
        when(wasteRepo.findAll()).thenReturn(List.of(ws1, ws2));
        when(wasteRepo.findByTeamIgnoreCase("ai-labs")).thenReturn(List.of(ws1, ws2));

        List<TeamWasteScoreDto> teams = service.getTeamWasteScores();
        assertEquals(1, teams.size());
        assertEquals("ai-labs", teams.get(0).getTeam());
        assertEquals(1, teams.get(0).getOrphanCount());
        assertEquals("CRITICAL", service.getTeamWasteScore("ai-labs").getWasteLevel());

        ModelEvaluationReport report = service.getModelEvaluationReport();
        assertTrue(report.getAnomalyDetection().getMeetsCa03PrecisionThreshold());
        assertTrue(report.getForecasting24h().getMeetsCa04Threshold());
    }

    @Test
    void controllerShouldExposeAllAnalyticsEndpoints() throws Exception {
        when(anomalyRepo.findAll()).thenReturn(List.of(
                AnomalyDetection.builder().resourceId("r1").provider("AWS").team("ai-labs")
                        .severity("CRITICAL").algorithm("VARIATIONAL_AUTOENCODER").build()));
        when(recRepo.findAll()).thenReturn(List.of(
                RightsizingRecommendation.builder().resourceId("r1").team("ai-labs")
                        .riskLevel("HIGH").orphanResource(true).orphanCategory("UNATTACHED_DISK")
                        .estimatedMonthlySavings(250.0).build()));
        when(recRepo.findByOrphanResourceTrue()).thenReturn(List.of(
                RightsizingRecommendation.builder().resourceId("r1").orphanResource(true)
                        .orphanCategory("UNATTACHED_DISK").build()));
        when(forecastRepo.findAll()).thenReturn(List.of(
                CostForecast.builder().team("ai-labs").horizonHours(24).mapePercent(4.2).build()));
        when(wasteRepo.findAll()).thenReturn(List.of(
                ResourceWasteScore.builder().resourceId("r1").team("ai-labs")
                        .overallWasteScore(92.0).billingAmount(500.0).estimatedMonthlyWaste(400.0).orphanResource(true).build()));

        mockMvc.perform(post("/api/analytics/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"externalResourceId\":\"i-1\",\"provider\":\"AWS\",\"resourceType\":\"GPU_INSTANCE\",\"billingAmount\":3500,\"cpuUtilization\":2.0,\"attached\":true,\"teamTag\":\"ai-labs\",\"environmentTag\":\"prod\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anomalyDetected").value(true));

        mockMvc.perform(post("/api/analytics/forecast/ai-labs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"historicalDailyCosts\":[3100,3200,3250,3300,3380,3420,3490]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.horizonHours").value(24))
                .andExpect(jsonPath("$.modelName").value("HYBRID_GBM_LSTM"));

        mockMvc.perform(get("/api/analytics/anomalies?severity=CRITICAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].resourceId").value("r1"));

        mockMvc.perform(get("/api/analytics/orphans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orphanCategory").value("UNATTACHED_DISK"));

        mockMvc.perform(get("/api/analytics/waste-scores/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].team").value("ai-labs"));

        mockMvc.perform(get("/api/analytics/metrics/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anomalyDetection.meetsCa03PrecisionThreshold").value(true))
                .andExpect(jsonPath("$.forecasting24h.meetsCa04Threshold").value(true));

        mockMvc.perform(get("/api/analytics/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAnomalies").value(1))
                .andExpect(jsonPath("$.estimatedMonthlySavings").value(250.0));
    }
}
