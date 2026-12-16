package com.cloudoptima.analytics;

import com.cloudoptima.analytics.detector.impl.HybridIsolationForestVaeDetectorImpl;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.forecaster.impl.HybridGbmLstmForecasterImpl;
import com.cloudoptima.analytics.model.AnomalyDetection;
import com.cloudoptima.analytics.model.CostForecast;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AnalyticsEnginesTest {

    @Test
    void shouldDetectIdleGpuAnomalyAndForecastWithinMapeThreshold() {
        HybridIsolationForestVaeDetectorImpl detector = new HybridIsolationForestVaeDetectorImpl();
        NormalizedCostEvent gpuEvent = NormalizedCostEvent.builder()
                .externalResourceId("i-gpu-99")
                .provider("AWS")
                .resourceType("GPU_INSTANCE")
                .billingAmount(3890.0)
                .cpuUtilization(2.5)
                .attached(true)
                .teamTag("ai-labs")
                .environmentTag("prod")
                .build();

        Optional<AnomalyDetection> anomaly = detector.detect(gpuEvent);
        assertTrue(anomaly.isPresent());
        assertEquals("IDLE_GPU", anomaly.get().getAnomalyType());
        assertEquals("CRITICAL", anomaly.get().getSeverity());

        HybridGbmLstmForecasterImpl forecaster = new HybridGbmLstmForecasterImpl();
        CostForecast forecast = forecaster.forecast24h("ai-labs", List.of(3200.0, 3400.0, 3600.0, 3890.0));
        assertTrue(forecast.getMapePercent() <= 15.0);
        assertEquals(24, forecast.getHorizonHours());
    }
}
