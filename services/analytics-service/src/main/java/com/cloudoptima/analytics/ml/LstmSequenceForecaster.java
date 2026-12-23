package com.cloudoptima.analytics.ml;

import java.util.List;
import java.util.Random;

/**
 * Cellule LSTM (Long Short-Term Memory) légère en Java pur pour capturer la mémoire séquentielle
 * des séries temporelles de coûts cloud (EF-ANA-02).
 * Portes : oubli (f_t), entrée (i_t), candidate (g_t), sortie (o_t), état cellule (c_t), état caché (h_t).
 */
public class LstmSequenceForecaster {

    private final int hiddenSize;
    private final Random random;

    // Input weight (hidden x 1) & recurrent weights (hidden x hidden) + biases for gates [f, i, g, o]
    private final double[] wfx, wix, wgx, wox;
    private final double[][] wfh, wih, wgh, woh;
    private final double[] bf, bi, bg, bo;

    // Linear output projection h_t -> y_{t+1}
    private final double[] wOut;
    private double bOut;

    private double mean = 0.0;
    private double std = 1.0;
    private boolean fitted = false;

    public LstmSequenceForecaster(int hiddenSize, long seed) {
        this.hiddenSize = hiddenSize;
        this.random = new Random(seed);

        wfx = initVec(hiddenSize, 0.2);
        wix = initVec(hiddenSize, 0.2);
        wgx = initVec(hiddenSize, 0.2);
        wox = initVec(hiddenSize, 0.2);

        wfh = initMat(hiddenSize, hiddenSize, 0.15);
        wih = initMat(hiddenSize, hiddenSize, 0.15);
        wgh = initMat(hiddenSize, hiddenSize, 0.15);
        woh = initMat(hiddenSize, hiddenSize, 0.15);

        bf = new double[hiddenSize];
        for (int k = 0; k < hiddenSize; k++) bf[k] = 1.0; // Forget gate bias init = 1.0
        bi = new double[hiddenSize];
        bg = new double[hiddenSize];
        bo = new double[hiddenSize];

        wOut = initVec(hiddenSize, 0.2);
        bOut = 0.0;
    }

    public void fit(List<Double> series, int epochs, double learningRate) {
        if (series == null || series.size() < 2) {
            throw new IllegalArgumentException("Series must contain at least 2 points for LSTM training");
        }
        int n = series.size();
        mean = series.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double var = 0.0;
        for (double v : series) var += (v - mean) * (v - mean);
        std = Math.sqrt(var / n);
        if (std < 1e-3) std = Math.max(1.0, Math.abs(mean) * 0.05);

        double[] norm = new double[n];
        for (int t = 0; t < n; t++) norm[t] = (series.get(t) - mean) / std;

        // One-step-ahead BPTT training (truncated per transition for speed and stability)
        for (int epoch = 0; epoch < epochs; epoch++) {
            double lr = learningRate / (1.0 + 0.005 * epoch);
            double[] h = new double[hiddenSize];
            double[] c = new double[hiddenSize];

            for (int t = 0; t < n - 1; t++) {
                double x = norm[t];
                double target = norm[t + 1];
                StepCache sc = step(x, h, c);
                double pred = predictFromHidden(sc.hNext);
                double err = clamp(pred - target, -3.0, 3.0);

                // Output layer gradients
                double[] dH = new double[hiddenSize];
                for (int k = 0; k < hiddenSize; k++) {
                    dH[k] = err * wOut[k];
                    wOut[k] -= lr * err * sc.hNext[k];
                }
                bOut -= lr * err;

                // Gate gradients (truncated BPTT 1-step)
                for (int k = 0; k < hiddenSize; k++) {
                    double tanhC = Math.tanh(sc.cNext[k]);
                    double dO = dH[k] * tanhC * sc.o[k] * (1.0 - sc.o[k]);
                    double dC = dH[k] * sc.o[k] * (1.0 - tanhC * tanhC);
                    double dF = dC * c[k] * sc.f[k] * (1.0 - sc.f[k]);
                    double dI = dC * sc.g[k] * sc.i[k] * (1.0 - sc.i[k]);
                    double dG = dC * sc.i[k] * (1.0 - sc.g[k] * sc.g[k]);

                    wfx[k] -= lr * dF * x;
                    wix[k] -= lr * dI * x;
                    wgx[k] -= lr * dG * x;
                    wox[k] -= lr * dO * x;

                    bf[k] -= lr * dF;
                    bi[k] -= lr * dI;
                    bg[k] -= lr * dG;
                    bo[k] -= lr * dO;

                    for (int j = 0; j < hiddenSize; j++) {
                        wfh[k][j] -= lr * dF * h[j];
                        wih[k][j] -= lr * dI * h[j];
                        wgh[k][j] -= lr * dG * h[j];
                        woh[k][j] -= lr * dO * h[j];
                    }
                }
                h = sc.hNext;
                c = sc.cNext;
            }
        }
        this.fitted = true;
    }

    public double predictNext(List<Double> history) {
        if (!fitted) {
            throw new IllegalStateException("LstmSequenceForecaster must be fitted before prediction");
        }
        double[] h = new double[hiddenSize];
        double[] c = new double[hiddenSize];
        for (double v : history) {
            double x = (v - mean) / std;
            StepCache sc = step(x, h, c);
            h = sc.hNext;
            c = sc.cNext;
        }
        double normPred = predictFromHidden(h);
        return Math.max(0.0, normPred * std + mean);
    }

    private StepCache step(double x, double[] hPrev, double[] cPrev) {
        double[] f = new double[hiddenSize];
        double[] i = new double[hiddenSize];
        double[] g = new double[hiddenSize];
        double[] o = new double[hiddenSize];
        double[] cNext = new double[hiddenSize];
        double[] hNext = new double[hiddenSize];

        for (int k = 0; k < hiddenSize; k++) {
            double sf = wfx[k] * x + bf[k];
            double si = wix[k] * x + bi[k];
            double sg = wgx[k] * x + bg[k];
            double so = wox[k] * x + bo[k];
            for (int j = 0; j < hiddenSize; j++) {
                sf += wfh[k][j] * hPrev[j];
                si += wih[k][j] * hPrev[j];
                sg += wgh[k][j] * hPrev[j];
                so += woh[k][j] * hPrev[j];
            }
            f[k] = sigmoid(sf);
            i[k] = sigmoid(si);
            g[k] = Math.tanh(sg);
            o[k] = sigmoid(so);
            cNext[k] = f[k] * cPrev[k] + i[k] * g[k];
            hNext[k] = o[k] * Math.tanh(cNext[k]);
        }
        return new StepCache(f, i, g, o, cNext, hNext);
    }

    private double predictFromHidden(double[] h) {
        double sum = bOut;
        for (int k = 0; k < hiddenSize; k++) sum += wOut[k] * h[k];
        return sum;
    }

    private double[] initVec(int size, double scale) {
        double[] v = new double[size];
        for (int i = 0; i < size; i++) v[i] = random.nextGaussian() * scale;
        return v;
    }

    private double[][] initMat(int rows, int cols, double scale) {
        double[][] m = new double[rows][cols];
        for (int r = 0; r < rows; r++) m[r] = initVec(cols, scale);
        return m;
    }

    private static double sigmoid(double x) {
        double xc = clamp(x, -12.0, 12.0);
        return 1.0 / (1.0 + Math.exp(-xc));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private record StepCache(double[] f, double[] i, double[] g, double[] o, double[] cNext, double[] hNext) {
    }
}
