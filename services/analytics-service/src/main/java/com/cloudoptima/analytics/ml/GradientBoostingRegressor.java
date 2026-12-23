package com.cloudoptima.analytics.ml;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Gradient Boosting Regressor (GBM) implémenté en Java pur avec des arbres de régression
 * de profondeur 1 (decision stumps) optimisés séquentiellement sur les résidus quadratiques.
 */
public class GradientBoostingRegressor {

    private final int numEstimators;
    private final double learningRate;
    private double basePrediction;
    private final List<RegressionStump> stumps = new ArrayList<>();
    private boolean fitted = false;

    public GradientBoostingRegressor(int numEstimators, double learningRate) {
        this.numEstimators = numEstimators;
        this.learningRate = learningRate;
    }

    public void fit(List<double[]> features, double[] targets) {
        if (features == null || features.isEmpty() || targets == null || features.size() != targets.length) {
            throw new IllegalArgumentException("Invalid training dataset for GradientBoostingRegressor");
        }
        stumps.clear();
        int n = targets.length;
        basePrediction = Arrays.stream(targets).average().orElse(0.0);

        double[] predictions = new double[n];
        Arrays.fill(predictions, basePrediction);
        double[] residuals = new double[n];

        for (int m = 0; m < numEstimators; m++) {
            for (int i = 0; i < n; i++) {
                residuals[i] = targets[i] - predictions[i];
            }
            RegressionStump best = fitBestStump(features, residuals);
            if (best == null) {
                break;
            }
            stumps.add(best);
            for (int i = 0; i < n; i++) {
                predictions[i] += learningRate * best.predict(features.get(i));
            }
        }
        this.fitted = true;
    }

    public double predict(double[] x) {
        if (!fitted) {
            throw new IllegalStateException("GradientBoostingRegressor must be fitted before prediction");
        }
        double pred = basePrediction;
        for (RegressionStump stump : stumps) {
            pred += learningRate * stump.predict(x);
        }
        return pred;
    }

    public int getNumFittedStumps() {
        return stumps.size();
    }

    private RegressionStump fitBestStump(List<double[]> features, double[] residuals) {
        int n = features.size();
        int d = features.get(0).length;
        double bestSse = Double.POSITIVE_INFINITY;
        RegressionStump best = null;

        for (int f = 0; f < d; f++) {
            double[] col = new double[n];
            for (int i = 0; i < n; i++) col[i] = features.get(i)[f];
            double[] sorted = col.clone();
            Arrays.sort(sorted);

            for (int s = 0; s < n - 1; s++) {
                if (sorted[s] == sorted[s + 1]) continue;
                double threshold = 0.5 * (sorted[s] + sorted[s + 1]);

                double leftSum = 0.0, rightSum = 0.0;
                int leftCount = 0, rightCount = 0;
                for (int i = 0; i < n; i++) {
                    if (col[i] <= threshold) {
                        leftSum += residuals[i];
                        leftCount++;
                    } else {
                        rightSum += residuals[i];
                        rightCount++;
                    }
                }
                if (leftCount == 0 || rightCount == 0) continue;

                double leftMean = leftSum / leftCount;
                double rightMean = rightSum / rightCount;
                double sse = 0.0;
                for (int i = 0; i < n; i++) {
                    double err = residuals[i] - (col[i] <= threshold ? leftMean : rightMean);
                    sse += err * err;
                }
                if (sse < bestSse) {
                    bestSse = sse;
                    best = new RegressionStump(f, threshold, leftMean, rightMean);
                }
            }
        }
        return best;
    }

    private record RegressionStump(int feature, double threshold, double leftValue, double rightValue) {
        double predict(double[] x) {
            return x[feature] <= threshold ? leftValue : rightValue;
        }
    }
}
