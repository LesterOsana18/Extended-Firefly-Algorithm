// The Original Firefly Algorithm implementation based on the original source code with refactoring

package core;


import java.util.Arrays;

public class FireflyOriginal {

    private double gamma, alpha, alpha0, alphan;
    private int numFireflies, dimensions, generations;
    private double[][] fireflies;
    private double[] intensity;
    private double[] xmin;
    private double ymin;
    private int bestIndex;
    private double[] BEST;

    private f_xj function;

    public FireflyOriginal(f_xj function, int numFireflies, double[] lowerBound, double[] upperBound,
                           double gamma, double alpha0, double alphan, int generations) {
        this.function = function;
        this.numFireflies = numFireflies;
        this.dimensions = lowerBound.length;
        this.gamma = gamma;
        this.alpha0 = alpha0;
        this.alphan = alphan;
        this.generations = generations;

        fireflies = new double[numFireflies][dimensions];
        intensity = new double[numFireflies];
        xmin = new double[dimensions];
        BEST = new double[generations];
        ymin = Double.MAX_VALUE;

        initializePopulation(lowerBound, upperBound);
        runOptimization();
    }

    private void initializePopulation(double[] lowerBound, double[] upperBound) {
        for (int i = 0; i < numFireflies; i++) {
            for (int d = 0; d < dimensions; d++) {
                fireflies[i][d] = lowerBound[d] + Math.random() * (upperBound[d] - lowerBound[d]);
            }
            intensity[i] = function.func(fireflies[i]);
            if (intensity[i] < ymin) {
                ymin = intensity[i];
                bestIndex = i;
                xmin = Arrays.copyOf(fireflies[i], dimensions);
                alpha = alpha0;
            }
        }
    }

    private void runOptimization() {
        double t = 0.0;

        for (int gen = 0; gen < generations; gen++) {
            for (int i = 0; i < numFireflies; i++) {
                double fi = function.func(fireflies[i]);

                for (int j = 0; j < numFireflies; j++) {
                    double fj = function.func(fireflies[j]);

                    if (fi < fj) { // Move i toward brighter j
                        double beta = attractiveness(i, j);
                        for (int d = 0; d < dimensions; d++) {
                            if (fireflies[i][d] != xmin[d]) {
                                fireflies[i][d] = (1 - beta) * fireflies[i][d] + beta * fireflies[j][d]
                                        + alpha * (Math.random() - 0.5);
                            }
                        }
                    } else { // Random walk
                        for (int d = 0; d < dimensions; d++) {
                            fireflies[i][d] += alpha * (Math.random() - 0.5);
                        }
                    }
                }

                // Update intensity and best
                fi = function.func(fireflies[i]);
                intensity[i] = fi;
                if (fi < ymin) {
                    ymin = fi;
                    bestIndex = i;
                    xmin = Arrays.copyOf(fireflies[i], dimensions);
                }
            }

            // Random walk for the best firefly
            for (int d = 0; d < dimensions; d++) {
                fireflies[bestIndex][d] += alpha * (Math.random() - 0.5);
            }
            intensity[bestIndex] = function.func(fireflies[bestIndex]);
            if (intensity[bestIndex] < ymin) {
                ymin = intensity[bestIndex];
            }

            // Update alpha (randomness)
            t = 0.1 * gen;
            alpha = alphan + (alpha0 - alphan) * Math.exp(-t);

            // Save best for this generation
            BEST[gen] = ymin;
        }
    }

    private double distance(int i, int j) {
        double sum = 0;
        for (int d = 0; d < dimensions; d++) {
            sum += (fireflies[i][d] - fireflies[j][d]) * (fireflies[i][d] - fireflies[j][d]);
        }
        return Math.sqrt(sum);
    }

    private double attractiveness(int i, int j) {
        double d = distance(i, j);
        return intensity[i] / (1 + gamma * d * d); // Linear attractiveness
    }

    public double[] getXmin() {
        return xmin;
    }

    public double getYmin() {
        return ymin;
    }

    public void printResult() {
        System.out.println("Optimized value = " + ymin);
        for (int d = 0; d < dimensions; d++) {
            System.out.println("x[" + d + "] = " + xmin[d]);
        }
    }
}
