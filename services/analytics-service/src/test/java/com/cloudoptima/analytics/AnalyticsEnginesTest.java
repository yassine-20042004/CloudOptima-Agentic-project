package com.cloudoptima.analytics;

import com.cloudoptima.analytics.detector.impl.HybridIsolationForestVaeDetectorImpl;
import com.cloudoptima.analytics.dto.ModelEvaluationReport;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.forecaster.impl.HybridGbmLstmForecasterImpl;
import com.cloudoptima.analytics.ml.SidecarMlClient;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import com.cloudoptima.analytics.model.ResourceWasteScore;
import com.cloudoptima.analytics.model.RightsizingRecommendation;
import com.cloudoptima.analytics.recommender.WasteScoreCalculator;
import com.cloudoptima.analytics.recommender.impl.RightsizingRecommenderImpl;
import com.cloudoptima.analytics.service.ModelEvaluationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AnalyticsEnginesTest {

    private HybridIsolationForestVaeDetectorImpl detector;
    private HybridGbmLstmForecasterImpl forecaster;
    private RightsizingRecommenderImpl recommender;
    private WasteScoreCalculator wasteScoreCalculator;
    private ModelEvaluationService evaluationService;

    @BeforeEach
    void setUp() {
        SidecarMlClient sidecar = new SidecarMlClient(false, "http://localhost:8095", 200);
        detector = new HybridIsolationForestVaeDetectorImpl(sidecar);
        forecaster = new HybridGbmLstmForecasterImpl(sidecar);
        wasteScoreCalculator = new WasteScoreCalculator();
        recommender = new RightsizingRecommenderImpl(wasteScoreCalculator);
        evaluationService = new ModelEvaluationService(detector, forecaster, sidecar);
    }

    @Test
    void shouldDetectIdleGpuAnomalyAndForecastWithinMapeThreshold() {
        NormalizedCostEvent gpuEvent = NormalizedCostEvent.builder()
                .externalResourceId("i-gpu-99")
                .provider("AWS")
                .resourceType("GPU_INSTANCE")
                .billingAmount(3890.0)
                .cpuUtilization(2.5)
                .memoryUtilization(6.0)
                .attached(true)
                .resourceState("running")
                .teamTag("ai-labs")
                .environmentTag("prod")
                .build();

        Optional<AnomalyDetection> anomaly = detector.detect(gpuEvent);
        assertTrue(anomaly.isPresent());
        assertEquals("IDLE_GPU", anomaly.get().getAnomalyType());
        assertEquals("CRITICAL", anomaly.get().getSeverity());
        assertEquals("VARIATIONAL_AUTOENCODER", anomaly.get().getAlgorithm());
        assertNotNull(anomaly.get().getIsolationForestScore());
        assertNotNull(anomaly.get().getVaeScore());
        assertEquals("JAVA_NATIVE_IF_VAE", anomaly.get().getDetectionEngine());

        CostForecast forecast = forecaster.forecast24h("ai-labs",
                List.of(3200.0, 3300.0, 3350.0, 3420.0, 3490.0, 3550.0, 3600.0, 3680.0));
        assertTrue(forecast.getMapePercent() <= 15.0, "MAPE exceeded 15%: " + forecast.getMapePercent());
        assertEquals(24, forecast.getHorizonHours());
        assertEquals("WALK_FORWARD_BACKTEST", forecast.getEvaluationMethod());
        assertNotNull(forecast.getHourlyBreakdownJson());
        assertTrue(forecast.getHourlyBreakdownJson().contains("\"hour\":23"));
        assertNotNull(forecast.getGbmComponent());
        assertNotNull(forecast.getLstmComponent());
    }

    @Test
    void shouldDetectCostSpikeAndGradualDriftAndIgnoreHealthyVm() {
        NormalizedCostEvent spike = NormalizedCostEvent.builder()
                .externalResourceId("vm-spike-1").provider("AWS").resourceType("COMPUTE_VM")
                .billingAmount(720.0).cpuUtilization(68.0).memoryUtilization(70.0)
                .attached(true).resourceState("running").teamTag("ops").environmentTag("prod").build();
        Optional<AnomalyDetection> spikeRes = detector.detect(spike);
        assertTrue(spikeRes.isPresent());
        assertEquals("COST_SPIKE", spikeRes.get().getAnomalyType());
        assertEquals("ISOLATION_FOREST", spikeRes.get().getAlgorithm());

        NormalizedCostEvent drift = NormalizedCostEvent.builder()
                .externalResourceId("vm-drift-1").provider("AZURE").resourceType("COMPUTE_VM")
                .billingAmount(320.0).cpuUtilization(6.0).memoryUtilization(11.0)
                .attached(true).resourceState("running").teamTag("ops").environmentTag("staging").build();
        Optional<AnomalyDetection> driftRes = detector.detect(drift);
        assertTrue(driftRes.isPresent());
        assertEquals("GRADUAL_DRIFT", driftRes.get().getAnomalyType());

        NormalizedCostEvent healthy = NormalizedCostEvent.builder()
                .externalResourceId("vm-healthy-1").provider("AWS").resourceType("COMPUTE_VM")
                .billingAmount(178.0).cpuUtilization(60.0).memoryUtilization(65.0)
                .attached(true).resourceState("running").teamTag("ops").environmentTag("prod").build();
        assertTrue(detector.detect(healthy).isEmpty());
    }

    @Test
    void shouldDetectAllFourOrphanCategoriesAndCalculateWasteScores() {
        NormalizedCostEvent disk = NormalizedCostEvent.builder()
                .externalResourceId("vol-1").provider("AWS").resourceType("STORAGE_DISK")
                .billingAmount(200.0).attached(false).resourceState("unattached")
                .teamTag("data").environmentTag("dev").build();
        NormalizedCostEvent snapshot = NormalizedCostEvent.builder()
                .externalResourceId("snap-1").provider("AWS").resourceType("SNAPSHOT")
                .billingAmount(90.0).attached(false).resourceState("obsolete")
                .teamTag("data").environmentTag("dev").build();
        NormalizedCostEvent stoppedVm = NormalizedCostEvent.builder()
                .externalResourceId("vm-stop").provider("AZURE").resourceType("COMPUTE_VM")
                .billingAmount(180.0).attached(true).resourceState("deallocated")
                .teamTag("finops").environmentTag("dev").build();
        NormalizedCostEvent ip = NormalizedCostEvent.builder()
                .externalResourceId("eip-1").provider("AWS").resourceType("ELASTIC_IP")
                .billingAmount(30.0).attached(false).resourceState("unassociated")
                .teamTag("ops").environmentTag("dev").build();

        assertEquals("UNATTACHED_DISK", recommender.evaluate(disk).orElseThrow().getOrphanCategory());
        assertEquals("OBSOLETE_SNAPSHOT", recommender.evaluate(snapshot).orElseThrow().getOrphanCategory());
        assertEquals("STOPPED_VM", recommender.evaluate(stoppedVm).orElseThrow().getOrphanCategory());
        assertEquals("UNASSOCIATED_IP", recommender.evaluate(ip).orElseThrow().getOrphanCategory());

        ResourceWasteScore diskWaste = wasteScoreCalculator.calculate(disk);
        assertTrue(diskWaste.getOverallWasteScore() >= 90.0);
        assertEquals("CRITICAL", diskWaste.getWasteLevel());
        assertTrue(diskWaste.getOrphanResource());
    }

    @Test
    void shouldGenerateTypeSpecificRightsizingRecommendations() {
        NormalizedCostEvent gpu = NormalizedCostEvent.builder()
                .externalResourceId("gpu-1").provider("AWS").resourceType("GPU_INSTANCE")
                .billingAmount(3000.0).cpuUtilization(5.0).memoryUtilization(10.0)
                .attached(true).resourceState("running").teamTag("ai-labs").environmentTag("prod").build();
        RightsizingRecommendation gpuRec = recommender.evaluate(gpu).orElseThrow();
        assertEquals("DOWNSIZE", gpuRec.getRecommendedAction());
        assertEquals("HIGH", gpuRec.getRiskLevel());
        assertTrue(gpuRec.getEstimatedMonthlySavings() > 2000.0);

        NormalizedCostEvent db = NormalizedCostEvent.builder()
                .externalResourceId("db-1").provider("AZURE").resourceType("DATABASE")
                .billingAmount(600.0).cpuUtilization(10.0).memoryUtilization(25.0)
                .attached(true).resourceState("running").teamTag("core").environmentTag("staging").build();
        assertEquals("MEDIUM", recommender.evaluate(db).orElseThrow().getRiskLevel());

        NormalizedCostEvent k8s = NormalizedCostEvent.builder()
                .externalResourceId("k8s-1").provider("AWS").resourceType("KUBERNETES_NODE")
                .billingAmount(300.0).cpuUtilization(15.0).memoryUtilization(28.0)
                .attached(true).resourceState("running").teamTag("ops").environmentTag("prod").build();
        assertEquals("DOWNSIZE", recommender.evaluate(k8s).orElseThrow().getRecommendedAction());
    }

    @Test
    void shouldMeetCa03PrecisionAbove90AndCa04MapeBelow15() {
        ModelEvaluationReport report = evaluationService.evaluateAllModels();
        assertNotNull(report);
        assertTrue(report.getAnomalyDetection().getMeetsCa03PrecisionThreshold(),
                "CA-03 Precision <= 90%: " + report.getAnomalyDetection().getPrecisionPercent());
        assertTrue(report.getAnomalyDetection().getPrecisionPercent() > 90.0);
        assertTrue(report.getAnomalyDetection().getMeetsCa03LatencyThreshold());
        assertTrue(report.getForecasting24h().getMeetsCa04Threshold(),
                "CA-04 MAPE > 15%: max=" + report.getForecasting24h().getMaxMapePercent());
    }
}
