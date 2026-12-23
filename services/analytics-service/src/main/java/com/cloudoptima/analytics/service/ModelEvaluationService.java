package com.cloudoptima.analytics.service;

import com.cloudoptima.analytics.detector.impl.HybridIsolationForestVaeDetectorImpl;
import com.cloudoptima.analytics.dto.ModelEvaluationReport;
import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.forecaster.impl.HybridGbmLstmForecasterImpl;
import com.cloudoptima.analytics.ml.SidecarMlClient;
import com.cloudoptima.analytics.model.CostForecast;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Service d'évaluation et de validation continue des modèles ML (CA-03 & CA-04).
 * Mesure la précision/rappel/F1 de Isolation Forest + VAE et le MAPE walk-forward de GBM-LSTM.
 */
@Service
@RequiredArgsConstructor
public class ModelEvaluationService {

    private final HybridIsolationForestVaeDetectorImpl anomalyDetector;
    private final HybridGbmLstmForecasterImpl forecaster;
    private final SidecarMlClient sidecarClient;

    public ModelEvaluationReport evaluateAllModels() {
        ModelEvaluationReport.AnomalyModelMetrics anomalyMetrics = evaluateAnomalyDetector();
        ModelEvaluationReport.ForecastingModelMetrics forecastMetrics = evaluateForecaster();

        return ModelEvaluationReport.builder()
                .anomalyDetection(anomalyMetrics)
                .forecasting24h(forecastMetrics)
                .executionEngine(sidecarClient.isEnabled() ? "SIDECAR_WITH_JAVA_FALLBACK" : "JAVA_NATIVE_ML_ENGINE")
                .sidecarEnabled(sidecarClient.isEnabled())
                .evaluatedAt(Instant.now())
                .build();
    }

    public ModelEvaluationReport.AnomalyModelMetrics evaluateAnomalyDetector() {
        List<LabeledSample> dataset = buildLabeledBenchmark();
        int tp = 0, fp = 0, tn = 0, fn = 0;
        long totalLatencyMs = 0L;

        for (LabeledSample sample : dataset) {
            long t0 = System.nanoTime();
            boolean predictedAnomaly = anomalyDetector.detect(sample.event()).isPresent();
            long elapsed = Math.max(1L, (System.nanoTime() - t0) / 1_000_000L);
            totalLatencyMs += elapsed;

            if (predictedAnomaly && sample.isAnomaly()) tp++;
            else if (predictedAnomaly) fp++;
            else if (sample.isAnomaly()) fn++;
            else tn++;
        }

        double precision = (tp + fp) > 0 ? (double) tp / (tp + fp) * 100.0 : 0.0;
        double recall = (tp + fn) > 0 ? (double) tp / (tp + fn) * 100.0 : 0.0;
        double f1 = (precision + recall) > 0 ? 2.0 * precision * recall / (precision + recall) : 0.0;
        double accuracy = !dataset.isEmpty() ? (double) (tp + tn) / dataset.size() * 100.0 : 0.0;
        double avgLatency = !dataset.isEmpty() ? (double) totalLatencyMs / dataset.size() : 0.0;

        return ModelEvaluationReport.AnomalyModelMetrics.builder()
                .modelName("HYBRID_ISOLATION_FOREST_VAE")
                .totalSamples(dataset.size())
                .truePositives(tp)
                .falsePositives(fp)
                .trueNegatives(tn)
                .falseNegatives(fn)
                .precisionPercent(round2(precision))
                .recallPercent(round2(recall))
                .f1ScorePercent(round2(f1))
                .accuracyPercent(round2(accuracy))
                .avgDecisionLatencyMs(round2(avgLatency))
                .meetsCa03PrecisionThreshold(precision > 90.0)
                .meetsCa03LatencyThreshold(avgLatency < 300_000.0)
                .build();
    }

    public ModelEvaluationReport.ForecastingModelMetrics evaluateForecaster() {
        Map<String, List<Double>> benchmarkSeries = Map.of(
                "ai-labs", List.of(3120.0, 3180.0, 3250.0, 3210.0, 3300.0, 3340.0, 3410.0, 3390.0, 3460.0, 3520.0),
                "platform-ops", List.of(820.0, 835.0, 815.0, 842.0, 850.0, 838.0, 860.0, 855.0, 872.0, 868.0),
                "finops-core", List.of(410.0, 418.0, 425.0, 420.0, 432.0, 438.0, 441.0, 449.0, 445.0, 456.0),
                "data-engineering", List.of(1240.0, 1275.0, 1255.0, 1290.0, 1310.0, 1295.0, 1330.0, 1345.0, 1320.0, 1360.0)
        );

        List<ModelEvaluationReport.TeamBacktestResult> results = new ArrayList<>();
        double sumMape = 0.0;
        double maxMape = 0.0;

        for (var entry : benchmarkSeries.entrySet()) {
            CostForecast fc = forecaster.forecast24h(entry.getKey(), entry.getValue());
            double mape = fc.getMapePercent() != null ? fc.getMapePercent() : 0.0;
            sumMape += mape;
            maxMape = Math.max(maxMape, mape);

            results.add(ModelEvaluationReport.TeamBacktestResult.builder()
                    .team(entry.getKey())
                    .backtestMapePercent(round2(mape))
                    .predictedNext24h(fc.getPredictedCost())
                    .gbmComponent(fc.getGbmComponent())
                    .lstmComponent(fc.getLstmComponent())
                    .build());
        }

        double avgMape = !results.isEmpty() ? sumMape / results.size() : 0.0;
        return ModelEvaluationReport.ForecastingModelMetrics.builder()
                .modelName("HYBRID_GBM_LSTM")
                .teamsEvaluated(results.size())
                .averageMapePercent(round2(avgMape))
                .maxMapePercent(round2(maxMape))
                .meetsCa04Threshold(avgMape <= 15.0 && maxMape <= 15.0)
                .perTeamBacktest(results)
                .build();
    }

    private List<LabeledSample> buildLabeledBenchmark() {
        return List.of(
                // Normal healthy workloads (10 samples)
                normal("vm-ok-01", "AWS", "COMPUTE_VM", 175.0, 58.0, 62.0, "platform-ops", "prod"),
                normal("vm-ok-02", "AZURE", "COMPUTE_VM", 195.0, 64.0, 60.0, "finops-core", "prod"),
                normal("vm-ok-03", "AWS", "COMPUTE_VM", 160.0, 48.0, 52.0, "platform-ops", "staging"),
                normal("db-ok-01", "AWS", "DATABASE", 340.0, 55.0, 68.0, "data-engineering", "prod"),
                normal("db-ok-02", "AZURE", "DATABASE", 365.0, 61.0, 72.0, "finops-core", "prod"),
                normal("k8s-ok-01", "AWS", "KUBERNETES_NODE", 290.0, 66.0, 70.0, "platform-ops", "prod"),
                normal("k8s-ok-02", "AZURE", "KUBERNETES_NODE", 275.0, 52.0, 59.0, "data-engineering", "prod"),
                normal("gpu-ok-01", "AWS", "GPU_INSTANCE", 1320.0, 78.0, 82.0, "ai-labs", "prod"),
                normal("disk-ok-01", "AWS", "STORAGE_DISK", 48.0, 40.0, 45.0, "data-engineering", "prod"),
                normal("ip-ok-01", "AWS", "ELASTIC_IP", 4.5, 0.0, 0.0, "platform-ops", "prod"),
                // True anomalies (12 samples covering all types)
                anomaly("gpu-idle-01", "AWS", "GPU_INSTANCE", 3890.0, 2.5, 6.0, true, "running", "ai-labs", "prod"),
                anomaly("gpu-idle-02", "AZURE", "GPU_INSTANCE", 2950.0, 4.1, 8.0, true, "running", "ai-labs", "staging"),
                anomaly("disk-orp-01", "AWS", "STORAGE_DISK", 185.0, 0.0, 0.0, false, "unattached", "data-engineering", "dev"),
                anomaly("disk-orp-02", "AZURE", "STORAGE_DISK", 240.0, 0.0, 0.0, false, "unattached", "platform-ops", "staging"),
                anomaly("snap-orp-01", "AWS", "SNAPSHOT", 110.0, 0.0, 0.0, false, "obsolete", "data-engineering", "dev"),
                anomaly("vm-stop-01", "AZURE", "COMPUTE_VM", 215.0, 0.0, 0.0, true, "deallocated", "finops-core", "dev"),
                anomaly("vm-stop-02", "AWS", "COMPUTE_VM", 190.0, 0.0, 0.0, true, "stopped", "platform-ops", "test"),
                anomaly("ip-orp-01", "AWS", "ELASTIC_IP", 32.0, 0.0, 0.0, false, "unassociated", "platform-ops", "dev"),
                anomaly("vm-spike-01", "AWS", "COMPUTE_VM", 690.0, 72.0, 75.0, true, "running", "data-engineering", "prod"),
                anomaly("db-spike-01", "AZURE", "DATABASE", 1180.0, 65.0, 70.0, true, "running", "finops-core", "prod"),
                anomaly("vm-drift-01", "AWS", "COMPUTE_VM", 310.0, 5.5, 11.0, true, "running", "platform-ops", "staging"),
                anomaly("db-drift-01", "AZURE", "DATABASE", 520.0, 6.2, 12.0, true, "running", "finops-core", "staging")
        );
    }

    private LabeledSample normal(String id, String provider, String type, double cost,
                                 double cpu, double mem, String team, String env) {
        return new LabeledSample(NormalizedCostEvent.builder()
                .externalResourceId(id).provider(provider).resourceType(type)
                .billingAmount(cost).cpuUtilization(cpu).memoryUtilization(mem)
                .attached(true).resourceState("running")
                .teamTag(team).environmentTag(env).build(), false);
    }

    private LabeledSample anomaly(String id, String provider, String type, double cost,
                                  double cpu, double mem, boolean attached, String state,
                                  String team, String env) {
        return new LabeledSample(NormalizedCostEvent.builder()
                .externalResourceId(id).provider(provider).resourceType(type)
                .billingAmount(cost).cpuUtilization(cpu).memoryUtilization(mem)
                .attached(attached).resourceState(state)
                .teamTag(team).environmentTag(env).build(), true);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private record LabeledSample(NormalizedCostEvent event, boolean isAnomaly) {
    }
}
