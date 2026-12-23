package com.cloudoptima.analytics;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import com.cloudoptima.analytics.ml.GradientBoostingRegressor;
import com.cloudoptima.analytics.ml.IsolationForestModel;
import com.cloudoptima.analytics.ml.LstmSequenceForecaster;
import com.cloudoptima.analytics.ml.SidecarMlClient;
import com.cloudoptima.analytics.ml.VariationalAutoencoderModel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MlModelsTest {

    @Test
    void isolationForestShouldScoreOutliersHigherThanNormalPoints() {
        Random rng = new Random(7L);
        List<double[]> normal = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            normal.add(new double[]{1.0 + rng.nextGaussian() * 0.1, 0.55 + rng.nextGaussian() * 0.1, 0.6, 0.0, 0.0});
        }
        IsolationForestModel model = new IsolationForestModel(64, 64, 42L);
        model.fit(normal);

        assertTrue(model.isFitted());
        assertEquals(64, model.getNumTrees());
        double normalScore = model.score(new double[]{1.0, 0.55, 0.6, 0.0, 0.0});
        double outlierScore = model.score(new double[]{4.5, 0.03, 0.05, 1.0, 1.0});
        assertTrue(outlierScore > normalScore, "Expected outlier score > normal score (" + outlierScore + " vs " + normalScore + ")");
        assertTrue(outlierScore > 0.60);
    }

    @Test
    void vaeShouldAssignHigherAnomalyScoreToDriftedPoints() {
        Random rng = new Random(13L);
        List<double[]> normal = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double cpu = 0.55 + rng.nextGaussian() * 0.08;
            normal.add(new double[]{1.0 + rng.nextGaussian() * 0.1, cpu, cpu + 0.05, 0.0, 0.0});
        }
        VariationalAutoencoderModel vae = new VariationalAutoencoderModel(5, 8, 2, 0.05, 42L);
        vae.fit(normal, 40, 0.03);

        assertTrue(vae.isFitted());
        double normalErr = vae.reconstructionError(new double[]{1.0, 0.55, 0.6, 0.0, 0.0});
        double anomalyErr = vae.reconstructionError(new double[]{3.8, 0.02, 0.04, 1.0, 0.0});
        assertTrue(anomalyErr > normalErr, "Expected anomaly reconstruction error > normal");
        assertTrue(vae.score(new double[]{3.8, 0.02, 0.04, 1.0, 0.0}) > vae.score(new double[]{1.0, 0.55, 0.6, 0.0, 0.0}));
    }

    @Test
    void gradientBoostingRegressorShouldLearnTrend() {
        List<double[]> X = List.of(
                new double[]{100, 95, 90},
                new double[]{110, 100, 95},
                new double[]{120, 110, 100},
                new double[]{130, 120, 110},
                new double[]{140, 130, 120},
                new double[]{150, 140, 130}
        );
        double[] y = {110, 120, 130, 140, 150, 160};
        GradientBoostingRegressor gbm = new GradientBoostingRegressor(25, 0.3);
        gbm.fit(X, y);

        assertTrue(gbm.getNumFittedStumps() > 0);
        double pred = gbm.predict(new double[]{155, 145, 135});
        assertTrue(pred > 130.0 && pred < 180.0, "Prediction out of expected range: " + pred);
    }

    @Test
    void lstmSequenceForecasterShouldPredictReasonableNextCost() {
        List<Double> series = List.of(400.0, 405.0, 412.0, 418.0, 425.0, 430.0, 436.0, 442.0);
        LstmSequenceForecaster lstm = new LstmSequenceForecaster(5, 42L);
        lstm.fit(series, 40, 0.04);

        double next = lstm.predictNext(series);
        assertTrue(next > 380.0 && next < 500.0, "LSTM prediction out of reasonable range: " + next);
    }

    @Test
    void sidecarClientShouldFallbackGracefullyWhenDisabledOrUnreachable() {
        SidecarMlClient disabled = new SidecarMlClient(false, "http://localhost:8095", 200);
        assertFalse(disabled.isEnabled());
        assertTrue(disabled.scoreAnomaly(NormalizedCostEvent.builder().externalResourceId("x").build()).isEmpty());
        assertTrue(disabled.forecast24h("t", List.of(10.0, 12.0)).isEmpty());

        SidecarMlClient unreachable = new SidecarMlClient(true, "http://localhost:19999", 150);
        assertTrue(unreachable.scoreAnomaly(NormalizedCostEvent.builder().externalResourceId("x").build()).isEmpty());
        assertTrue(unreachable.forecast24h("t", List.of(10.0, 12.0)).isEmpty());
    }
}
