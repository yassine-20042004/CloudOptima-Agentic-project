package com.cloudoptima.analytics.ml;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Implémentation authentique de l'algorithme Isolation Forest (Liu, Ting & Zhou, 2008).
 * Isole les observations atypiques (pics de coût, GPU inactif, ressources orphelines)
 * via un ensemble d'arbres binaires aléatoires (iTrees).
 * Score : s(x, n) = 2^(-E[h(x)] / c(n)) ∈ [0, 1].
 */
public class IsolationForestModel {

    private static final double EULER_MASCHERONI = 0.5772156649;

    private final int numTrees;
    private final int maxSampleSize;
    private final Random random;
    private final List<IsolationNode> trees = new ArrayList<>();
    private int trainingSampleSize;
    private boolean fitted = false;

    public IsolationForestModel(int numTrees, int maxSampleSize, long seed) {
        this.numTrees = numTrees;
        this.maxSampleSize = maxSampleSize;
        this.random = new Random(seed);
    }

    public void fit(List<double[]> data) {
        if (data == null || data.isEmpty()) {
            throw new IllegalArgumentException("Training data for IsolationForest must not be empty");
        }
        trees.clear();
        int n = data.size();
        this.trainingSampleSize = Math.min(n, maxSampleSize);
        int maxDepth = Math.max(1, (int) Math.ceil(Math.log(Math.max(2, trainingSampleSize)) / Math.log(2.0)));

        for (int t = 0; t < numTrees; t++) {
            List<double[]> sample = subsample(data, trainingSampleSize);
            trees.add(buildTree(sample, 0, maxDepth));
        }
        this.fitted = true;
    }

    public double score(double[] point) {
        if (!fitted || trees.isEmpty()) {
            throw new IllegalStateException("IsolationForestModel must be fitted before scoring");
        }
        double totalPathLength = 0.0;
        for (IsolationNode tree : trees) {
            totalPathLength += pathLength(point, tree, 0);
        }
        double avgPath = totalPathLength / trees.size();
        double cn = averagePathLength(trainingSampleSize);
        if (cn <= 0.0) {
            return 0.5;
        }
        double raw = Math.pow(2.0, -avgPath / cn);
        return Math.max(0.0, Math.min(1.0, raw));
    }

    public boolean isFitted() {
        return fitted;
    }

    public int getNumTrees() {
        return numTrees;
    }

    public int getTrainingSampleSize() {
        return trainingSampleSize;
    }

    private List<double[]> subsample(List<double[]> data, int size) {
        List<double[]> copy = new ArrayList<>(data);
        List<double[]> result = new ArrayList<>(size);
        for (int i = 0; i < size && !copy.isEmpty(); i++) {
            int idx = random.nextInt(copy.size());
            result.add(copy.remove(idx));
        }
        return result;
    }

    private IsolationNode buildTree(List<double[]> points, int depth, int maxDepth) {
        if (depth >= maxDepth || points.size() <= 1) {
            return IsolationNode.leaf(points.size());
        }
        int numFeatures = points.get(0).length;
        // Pick a random feature with non-zero spread (up to numFeatures tries)
        int feature = -1;
        double minVal = 0.0;
        double maxVal = 0.0;
        for (int attempt = 0; attempt < numFeatures * 2; attempt++) {
            int candidate = random.nextInt(numFeatures);
            double lo = Double.POSITIVE_INFINITY;
            double hi = Double.NEGATIVE_INFINITY;
            for (double[] p : points) {
                if (p[candidate] < lo) lo = p[candidate];
                if (p[candidate] > hi) hi = p[candidate];
            }
            if (hi > lo) {
                feature = candidate;
                minVal = lo;
                maxVal = hi;
                break;
            }
        }
        if (feature == -1) {
            return IsolationNode.leaf(points.size());
        }

        double splitValue = minVal + random.nextDouble() * (maxVal - minVal);
        List<double[]> left = new ArrayList<>();
        List<double[]> right = new ArrayList<>();
        for (double[] p : points) {
            if (p[feature] < splitValue) {
                left.add(p);
            } else {
                right.add(p);
            }
        }
        if (left.isEmpty() || right.isEmpty()) {
            return IsolationNode.leaf(points.size());
        }
        return IsolationNode.branch(
                feature,
                splitValue,
                buildTree(left, depth + 1, maxDepth),
                buildTree(right, depth + 1, maxDepth)
        );
    }

    private double pathLength(double[] point, IsolationNode node, int currentDepth) {
        if (node.isLeaf) {
            return currentDepth + averagePathLength(node.size);
        }
        if (point[node.splitFeature] < node.splitValue) {
            return pathLength(point, node.left, currentDepth + 1);
        }
        return pathLength(point, node.right, currentDepth + 1);
    }

    static double averagePathLength(int n) {
        if (n <= 1) return 0.0;
        if (n == 2) return 1.0;
        double harmonic = Math.log(n - 1.0) + EULER_MASCHERONI;
        return 2.0 * harmonic - (2.0 * (n - 1.0) / n);
    }

    private static final class IsolationNode {
        final boolean isLeaf;
        final int size;
        final int splitFeature;
        final double splitValue;
        final IsolationNode left;
        final IsolationNode right;

        private IsolationNode(boolean isLeaf, int size, int splitFeature, double splitValue,
                              IsolationNode left, IsolationNode right) {
            this.isLeaf = isLeaf;
            this.size = size;
            this.splitFeature = splitFeature;
            this.splitValue = splitValue;
            this.left = left;
            this.right = right;
        }

        static IsolationNode leaf(int size) {
            return new IsolationNode(true, size, -1, 0.0, null, null);
        }

        static IsolationNode branch(int feature, double splitValue, IsolationNode left, IsolationNode right) {
            return new IsolationNode(false, 0, feature, splitValue, left, right);
        }
    }
}
