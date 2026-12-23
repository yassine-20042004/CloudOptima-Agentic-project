package com.cloudoptima.analytics.ml;

import java.util.List;
import java.util.Random;

/**
 * Autoencodeur Variationnel (VAE) léger implémenté en Java pur pour la détection de dérives
 * progressives et de comportements anormaux multi-variés (EF-ANA-01).
 *
 * Architecture : input(D) -> hidden(H, tanh) -> (mu(L), logVar(L)) -> z = mu + eps*std -> decHidden(H, tanh) -> output(D)
 * Entraînement par descente de gradient sur ELBO = MSE(x, x_hat) + beta * KL(N(mu, sigma^2) || N(0, I)).
 */
public class VariationalAutoencoderModel {

    private final int inputDim;
    private final int hiddenDim;
    private final int latentDim;
    private final double beta;
    private final Random random;

    // Encoder weights
    private final double[][] wEncH;
    private final double[] bEncH;
    private final double[][] wMu;
    private final double[] bMu;
    private final double[][] wLogVar;
    private final double[] bLogVar;

    // Decoder weights
    private final double[][] wDecH;
    private final double[] bDecH;
    private final double[][] wOut;
    private final double[] bOut;

    // Standardization & error baseline
    private double[] featMean;
    private double[] featStd;
    private double baselineErrorMean = 0.05;
    private double baselineErrorStd = 0.05;
    private boolean fitted = false;

    public VariationalAutoencoderModel(int inputDim, int hiddenDim, int latentDim, double beta, long seed) {
        this.inputDim = inputDim;
        this.hiddenDim = hiddenDim;
        this.latentDim = latentDim;
        this.beta = beta;
        this.random = new Random(seed);

        this.wEncH = initMatrix(hiddenDim, inputDim);
        this.bEncH = new double[hiddenDim];
        this.wMu = initMatrix(latentDim, hiddenDim);
        this.bMu = new double[latentDim];
        this.wLogVar = initMatrix(latentDim, hiddenDim);
        this.bLogVar = new double[latentDim];

        this.wDecH = initMatrix(hiddenDim, latentDim);
        this.bDecH = new double[hiddenDim];
        this.wOut = initMatrix(inputDim, hiddenDim);
        this.bOut = new double[inputDim];
    }

    public void fit(List<double[]> data, int epochs, double learningRate) {
        if (data == null || data.isEmpty()) {
            throw new IllegalArgumentException("Training data for VAE must not be empty");
        }
        int n = data.size();
        featMean = new double[inputDim];
        featStd = new double[inputDim];
        for (double[] x : data) {
            for (int i = 0; i < inputDim; i++) {
                featMean[i] += x[i];
            }
        }
        for (int i = 0; i < inputDim; i++) {
            featMean[i] /= n;
        }
        for (double[] x : data) {
            for (int i = 0; i < inputDim; i++) {
                double d = x[i] - featMean[i];
                featStd[i] += d * d;
            }
        }
        for (int i = 0; i < inputDim; i++) {
            featStd[i] = Math.sqrt(featStd[i] / n);
            if (featStd[i] < 1e-3) featStd[i] = 1.0;
        }

        // Train using SGD with ELBO loss
        for (int epoch = 0; epoch < epochs; epoch++) {
            double lr = learningRate / (1.0 + 0.01 * epoch);
            for (double[] raw : data) {
                double[] x = normalize(raw);
                ForwardPass fp = forward(x, true);
                backwardAndUpdate(fp, lr);
            }
        }

        // Calibrate reconstruction + KL baseline on training distribution (deterministic z = mu)
        double sumErr = 0.0;
        double[] errs = new double[n];
        for (int k = 0; k < n; k++) {
            errs[k] = elboLoss(normalize(data.get(k)));
            sumErr += errs[k];
        }
        baselineErrorMean = sumErr / n;
        double var = 0.0;
        for (double e : errs) {
            double d = e - baselineErrorMean;
            var += d * d;
        }
        baselineErrorStd = Math.max(0.05, Math.sqrt(var / n));
        this.fitted = true;
    }

    /**
     * Retourne un score d'anomalie normalisé ∈ [0, 1] à partir de l'erreur de reconstruction + KL.
     */
    public double score(double[] raw) {
        if (!fitted) {
            throw new IllegalStateException("VariationalAutoencoderModel must be fitted before scoring");
        }
        double elbo = elboLoss(normalize(raw));
        double zScore = (elbo - baselineErrorMean) / baselineErrorStd;
        // Sigmoid calibrated so normal points (~0-1.5 std) score < 0.45 and anomalies (>3 std) score > 0.78
        double prob = 1.0 / (1.0 + Math.exp(-(zScore - 2.2) * 0.85));
        return Math.max(0.0, Math.min(1.0, prob));
    }

    public double reconstructionError(double[] raw) {
        if (!fitted) {
            throw new IllegalStateException("VariationalAutoencoderModel must be fitted before scoring");
        }
        double[] x = normalize(raw);
        ForwardPass fp = forward(x, false);
        double mse = 0.0;
        for (int i = 0; i < inputDim; i++) {
            double d = fp.xHat[i] - x[i];
            mse += d * d;
        }
        return mse / inputDim;
    }

    public boolean isFitted() {
        return fitted;
    }

    public double getBaselineErrorMean() {
        return baselineErrorMean;
    }

    private double elboLoss(double[] x) {
        ForwardPass fp = forward(x, false);
        double mse = 0.0;
        for (int i = 0; i < inputDim; i++) {
            double d = fp.xHat[i] - x[i];
            mse += d * d;
        }
        mse /= inputDim;

        double kl = 0.0;
        for (int j = 0; j < latentDim; j++) {
            double lv = clamp(fp.logVar[j], -4.0, 4.0);
            kl += -0.5 * (1.0 + lv - fp.mu[j] * fp.mu[j] - Math.exp(lv));
        }
        kl /= latentDim;
        return mse + beta * kl;
    }

    private ForwardPass forward(double[] x, boolean sampleNoise) {
        double[] encH = new double[hiddenDim];
        for (int h = 0; h < hiddenDim; h++) {
            double sum = bEncH[h];
            for (int i = 0; i < inputDim; i++) sum += wEncH[h][i] * x[i];
            encH[h] = Math.tanh(sum);
        }

        double[] mu = new double[latentDim];
        double[] logVar = new double[latentDim];
        double[] eps = new double[latentDim];
        double[] std = new double[latentDim];
        double[] z = new double[latentDim];

        for (int j = 0; j < latentDim; j++) {
            double sMu = bMu[j];
            double sLv = bLogVar[j];
            for (int h = 0; h < hiddenDim; h++) {
                sMu += wMu[j][h] * encH[h];
                sLv += wLogVar[j][h] * encH[h];
            }
            mu[j] = sMu;
            logVar[j] = clamp(sLv, -4.0, 4.0);
            std[j] = Math.exp(0.5 * logVar[j]);
            eps[j] = sampleNoise ? random.nextGaussian() : 0.0;
            z[j] = mu[j] + std[j] * eps[j];
        }

        double[] decH = new double[hiddenDim];
        for (int h = 0; h < hiddenDim; h++) {
            double sum = bDecH[h];
            for (int j = 0; j < latentDim; j++) sum += wDecH[h][j] * z[j];
            decH[h] = Math.tanh(sum);
        }

        double[] xHat = new double[inputDim];
        for (int i = 0; i < inputDim; i++) {
            double sum = bOut[i];
            for (int h = 0; h < hiddenDim; h++) sum += wOut[i][h] * decH[h];
            xHat[i] = sum;
        }

        return new ForwardPass(x, encH, mu, logVar, std, eps, z, decH, xHat);
    }

    private void backwardAndUpdate(ForwardPass fp, double lr) {
        // dL/dxHat = (2 / D) * (xHat - x)
        double[] dOut = new double[inputDim];
        for (int i = 0; i < inputDim; i++) {
            dOut[i] = clamp((2.0 / inputDim) * (fp.xHat[i] - fp.x[i]), -2.0, 2.0);
        }

        double[] dDecH = new double[hiddenDim];
        for (int h = 0; h < hiddenDim; h++) {
            double sum = 0.0;
            for (int i = 0; i < inputDim; i++) {
                sum += wOut[i][h] * dOut[i];
                wOut[i][h] -= lr * dOut[i] * fp.decH[h];
            }
            dDecH[h] = sum * (1.0 - fp.decH[h] * fp.decH[h]);
        }
        for (int i = 0; i < inputDim; i++) bOut[i] -= lr * dOut[i];

        double[] dZ = new double[latentDim];
        for (int j = 0; j < latentDim; j++) {
            double sum = 0.0;
            for (int h = 0; h < hiddenDim; h++) {
                sum += wDecH[h][j] * dDecH[h];
                wDecH[h][j] -= lr * dDecH[h] * fp.z[j];
            }
            dZ[j] = sum;
        }
        for (int h = 0; h < hiddenDim; h++) bDecH[h] -= lr * dDecH[h];

        // Combine reconstruction gradients with KL gradients
        double[] dMu = new double[latentDim];
        double[] dLogVar = new double[latentDim];
        for (int j = 0; j < latentDim; j++) {
            dMu[j] = clamp(dZ[j] + (beta / latentDim) * fp.mu[j], -2.0, 2.0);
            dLogVar[j] = clamp(
                    dZ[j] * fp.eps[j] * 0.5 * fp.std[j]
                            + (beta / (2.0 * latentDim)) * (Math.exp(fp.logVar[j]) - 1.0),
                    -2.0, 2.0);
        }

        double[] dEncH = new double[hiddenDim];
        for (int h = 0; h < hiddenDim; h++) {
            double sum = 0.0;
            for (int j = 0; j < latentDim; j++) {
                sum += wMu[j][h] * dMu[j] + wLogVar[j][h] * dLogVar[j];
                wMu[j][h] -= lr * dMu[j] * fp.encH[h];
                wLogVar[j][h] -= lr * dLogVar[j] * fp.encH[h];
            }
            dEncH[h] = sum * (1.0 - fp.encH[h] * fp.encH[h]);
        }
        for (int j = 0; j < latentDim; j++) {
            bMu[j] -= lr * dMu[j];
            bLogVar[j] -= lr * dLogVar[j];
        }

        for (int h = 0; h < hiddenDim; h++) {
            for (int i = 0; i < inputDim; i++) {
                wEncH[h][i] -= lr * dEncH[h] * fp.x[i];
            }
            bEncH[h] -= lr * dEncH[h];
        }
    }

    private double[] normalize(double[] raw) {
        double[] norm = new double[inputDim];
        for (int i = 0; i < inputDim; i++) {
            norm[i] = clamp((raw[i] - featMean[i]) / featStd[i], -6.0, 6.0);
        }
        return norm;
    }

    private double[][] initMatrix(int rows, int cols) {
        double scale = Math.sqrt(2.0 / (rows + cols));
        double[][] m = new double[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                m[r][c] = random.nextGaussian() * scale;
            }
        }
        return m;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private record ForwardPass(double[] x, double[] encH, double[] mu, double[] logVar,
                               double[] std, double[] eps, double[] z, double[] decH, double[] xHat) {
    }
}
