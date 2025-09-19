// The New Firefly Algorithm implementation based on the original source code with refactoring
// plus changes on the attracivesness function and random walk of the best firefly

package core;

import java.util.Arrays;

/**
 * Firefly Algorithm (Xin-She Yang, 2008) implementation in Java.
 */
public class ExtendedFireflyAlgorithm {

    // Algorithm parameters
    private double gamma;           // Light absorption coefficient
    private double alpha;           // Randomization parameter / Randomness step size
    private double alpha0;          // Initial alpha
    private double alphaFinal;      // Final alpha
    private double beta0;           // Base attractiveness at r=0
    private double betaMin;         // Minimum attractiveness floor

    private int numFireflies; // Population size
    private int dimensions;   // Number of variables
    private int generations;  // Number of iterations

    // Hamming distance diversity control parameters
    private double diversityConstant; // Percentage for diversity threshold (c in the formula)
    private int stringLength; // Length L for binary encoding (for Hamming distance)
    private int bitsPerDimension; // Number of bits per dimension for binary encoding

    // Firefly states
    private double[][] fireflies; // Positions of fireflies
    private double[] brightness;  // Objective values
    private double[] bestSolution;
    private double bestValue;

    private ObjectiveFunction function;
    private DataLoader.Data data; // For Objective Function Filtering

    private double[] lowerBound;
    private double[] upperBound;

    // Optional per-iteration progress reporting
    public interface ProgressListener {
        void onIteration(int generation, double[] bestSolution, int reinitializedCount);
    }
    private ProgressListener progressListener;

    // Optional per-firefly step reporting (called many times)
    public interface StepListener {
        void onStep(double[] bestSolution);
    }
    private StepListener stepListener;

    /**
     * Constructor to initialize the Firefly Algorithm with Hamming Distance diversity control.
     */
    public ExtendedFireflyAlgorithm(
            ObjectiveFunction function,
            DataLoader.Data data, // For Objective Function Filtering
            int numFireflies,
            double[] lowerBound,
            double[] upperBound,
            double gamma,
            double beta0,
            double betaMin,
            double alpha0,
            double alphaFinal,
            int generations
    ) {
        // Validate muna if yung bound arrays have matching lengths
        if (lowerBound.length != upperBound.length) {
            throw new IllegalArgumentException(
                "Lower bound array length (" + lowerBound.length +
                ") must equal upper bound array length (" + upperBound.length + ")"
            );
        }

        this.function = function;
        this.data = data;
        this.numFireflies = numFireflies;
        this.dimensions = lowerBound.length;
        this.gamma = gamma;
        this.beta0 = beta0;
        this.betaMin = betaMin;
        this.alpha0 = alpha0;
        this.alphaFinal = alphaFinal;
        this.generations = generations;
        this.diversityConstant = 0.5;
        this.bitsPerDimension = 8;
        this.stringLength = dimensions * bitsPerDimension; // Total length L

        this.lowerBound = Arrays.copyOf(lowerBound, lowerBound.length);
        this.upperBound = Arrays.copyOf(upperBound, upperBound.length);

        this.fireflies = new double[numFireflies][dimensions];
        this.brightness = new double[numFireflies];
        this.bestSolution = new double[dimensions];
        this.bestValue = Double.MAX_VALUE;

        initializePopulation(lowerBound, upperBound);
    }

    /**
     * Initialize population randomly within given bounds.
     */
    private void initializePopulation(double[] lowerBound, double[] upperBound) {
        for (int i = 0; i < numFireflies; i++) {
            for (int d = 0; d < dimensions; d++) {
                fireflies[i][d] = lowerBound[d] + Math.random() * (upperBound[d] - lowerBound[d]);
                fireflies[i][d] = clamp(fireflies[i][d], d);
            }
            brightness[i] = function.evaluate(fireflies[i]);
            updateBest(fireflies[i], brightness[i]);
        }
        alpha = alpha0;
    }

    /**
     * Run the Firefly Algorithm optimization with diversity control.
     */
    public void optimize() {

        for (int gen = 0; gen < generations; gen++) {
            for (int i = 0; i < numFireflies; i++) {
                for (int j = 0; j < numFireflies; j++) {
                    if (brightness[i] > brightness[j]) { // move i toward brighter j
                        moveFirefly(i, j);
                    } else {
                        randomWalk(i);
                    }
                }

            // --- THE OBJECTIVE FUNCTION FILTERING ---
            // Check if the new position of firefly 'i' is feasible.
            boolean feasible = DomainConstraintEvaluator.isFeasible(fireflies[i], this.data, dimensions / data.C, data.C);//parameters: solution vector, base data, zone, personnel class

            if (feasible) {
                // If it's feasible, evaluate its fitness as normal.
                brightness[i] = function.evaluate(fireflies[i]);
            } else {
                // If it's infeasible, "discard" it by giving it the worst possible score.
                //Change this value to NEGATIVE_INFINITY when objective function is changed for maximization.
                brightness[i] = Double.POSITIVE_INFINITY;
            }
            // --- THE OBJECTIVE FUNCTION FILTERING ---

                updateBest(fireflies[i], brightness[i]);

                // High-frequency callback after updating each firefly i
                if (stepListener != null) {
                    stepListener.onStep(Arrays.copyOf(bestSolution, dimensions));
                }
            }

            // Apply diversity control using Hamming distance
            int reinitializedCount = applyDiversityControl(gen);

            // Random walk for the best firefly to avoid stagnation
            randomWalkBest();

            // Update randomness (alpha decreases over time)
            alpha = alphaFinal + (alpha0 - alphaFinal) * Math.exp(-0.1 * gen);

            // Progress callback after each generation
            if (progressListener != null) {
                progressListener.onIteration(gen + 1, Arrays.copyOf(bestSolution, dimensions), reinitializedCount);
            }
        }
    }

    /**
     * Apply diversity control using Hamming distance.
     * Returns the number of fireflies that were reinitialized.
     */
    private int applyDiversityControl(int generation) {
        double c = diversityConstant * Math.exp(-0.001 * generation);
        double threshold = c * stringLength; // TH = c × L
        int reinitializedCount = 0;
        boolean[] reinitialized = new boolean[numFireflies];

        for (int i = 0; i < numFireflies; i++) {
            if (reinitialized[i]) continue;

            for (int j = i + 1; j < numFireflies; j++) {
                if (reinitialized[j]) continue;

                double hammingDistance = calculateHammingDistance(fireflies[i], fireflies[j]);

                if (hammingDistance < threshold) {
                    // Reinitialize one of the two fireflies randomly
                    int toReinitialize = (Math.random() < 0.5) ? j : i;

                    if (!reinitialized[toReinitialize]) {
                        reinitializeFirefly(toReinitialize);
                        reinitialized[toReinitialize] = true;
                        reinitializedCount++;
                    }
                }
            }
        }

        return reinitializedCount;
    }

    /**
     * Calculate Hamming distance between two fireflies' solutions.
     * Uses binary encoding of the continuous values.
     */
    private double calculateHammingDistance(double[] solution1, double[] solution2) {
        String binaryStr1 = solutionToBinaryString(solution1);
        String binaryStr2 = solutionToBinaryString(solution2);

        int hammingDistance = 0;
        for (int k = 0; k < stringLength; k++) {
            if (binaryStr1.charAt(k) != binaryStr2.charAt(k)) {
                hammingDistance++;
            }
        }

        return hammingDistance;
    }

    /**
     * Convert a solution to binary string representation.
     */
    private String solutionToBinaryString(double[] solution) {
        StringBuilder binaryString = new StringBuilder();

        for (int d = 0; d < dimensions; d++) {
            // Normalize the value to [0, 1] range
            double normalizedValue = (solution[d] - lowerBound[d]) / (upperBound[d] - lowerBound[d]);

            // Convert to integer in range [0, 2^bitsPerDimension - 1]
            int maxValue = (1 << bitsPerDimension) - 1;
            int intValue = (int) Math.round(normalizedValue * maxValue);

            // Convert to binary string with fixed length
            String binaryPart = Integer.toBinaryString(intValue);
            while (binaryPart.length() < bitsPerDimension) {
                binaryPart = "0" + binaryPart;
            }

            binaryString.append(binaryPart);
        }

        return binaryString.toString();
    }

    /**
     * Reinitialize a firefly randomly.
     */
    private void reinitializeFirefly(int index) {
        for (int d = 0; d < dimensions; d++) {
            fireflies[index][d] = lowerBound[d] + Math.random() * (upperBound[d] - lowerBound[d]);
            fireflies[index][d] = clamp(fireflies[index][d], d);
        }
        brightness[index] = function.evaluate(fireflies[index]);
        updateBest(fireflies[index], brightness[index]);
    }

    /**
     * Move firefly i towards firefly j based on attractiveness.
     *
     * Extended Firefly Algorithm (EFA) modification:
     * Uses attractiveness with a minimum floor to prevent β from vanishing,
     * ensuring distant fireflies still influence each other.
     */
    private void moveFirefly(int i, int j) {
        double distance = euclideanDistance(fireflies[i], fireflies[j]);

        // Extended FA: use attractiveness with floor
        double beta = computeAttractivenessWithMin(distance, gamma, beta0, betaMin);

        for (int d = 0; d < dimensions; d++) {
            fireflies[i][d] = fireflies[i][d]
                            + beta * (fireflies[j][d] - fireflies[i][d])
                            + alpha * (Math.random() - 0.5);
            fireflies[i][d] = clamp(fireflies[i][d], d);
        }
    }

    /**
     * Random walk for a given firefly.
     */
    private void randomWalk(int i) {
        for (int d = 0; d < dimensions; d++) {
            fireflies[i][d] += alpha * (Math.random() - 0.5);
            fireflies[i][d] = clamp(fireflies[i][d], d);
        }
    }

    /**
     * Random walk for the best firefly to avoid stagnation.
     */
    private void randomWalkBest() {
        // Propose a perturbation of the current best; accept only if it improves the objective
        double[] candidate = Arrays.copyOf(bestSolution, dimensions);
        for (int d = 0; d < dimensions; d++) {
            candidate[d] += alpha * (Math.random() - 0.5);
            candidate[d] = clamp(candidate[d], d);
        }
        double value = function.evaluate(candidate);
        updateBest(candidate, value);
    }

    /**
     * Compute the self-adaptive inertia weight for the current iteration.
     *
     * This method should not mutate state; it just returns the scalar w_t.
     *
     * Think of this as a "knob" that starts near w1 and slowly moves toward w2 as the algorithm runs from iteration 1 to T.
     * The parameter b controls how quickly it slides from w1 to w2.
     *
     * @param t current iteration (1-based recommended)
     * @param T maximum number of iterations (generations)
     * @param w1 initial inertia weight (e.g., 0.9)
     * @param w2 final inertia weight (e.g., 0.4)
     * @param b decay strength (e.g., 1.0)
     * @return the inertia weight w_t for iteration t
     */
    public double computeSelfAdaptiveInertiaWeight(int t, int T, double w1, double w2, double b) {

        // If any inputs are not real numbers, we cannot compute a sensible value, so return NaN.
        if (Double.isNaN(w1) || Double.isNaN(w2) || Double.isNaN(b)) {
            return Double.NaN;
        }

        // Keep iteration values in a safe range.
        // - We force T to be at least 1 so we can use it in divisions/logs.
        // - We clamp t into [1, T] so "current iteration" is always valid.
        int Tmax = Math.max(1, T);
        int tt   = Math.min(Math.max(1, t), Tmax);

        // Compute the progress term log_T(t) = ln(t)/ln(T), which smoothly
        // - scales from 0 (when t=1) to 1 (when t=T). If T<=1, ln(T) is not
        // - useful, so we use a simple linear progress instead.
        double logDen = Math.log(Tmax);
        double progress;
        if (logDen > 0.0) {
            progress = Math.log(tt) / logDen; // result in [0, 1]
        } else {
            // Fallback: linear progress. When T==1, define progress=1 at t=1.
            progress = (Tmax == 1) ? 1.0 : (double) (tt - 1) / (double) (Tmax - 1);
        }

        // Apply the formula: w_t = w1 - b * (w1 - w2) * progress
        // - When t=1, progress≈0 so w_t≈w1 (more exploration).
        // - When t=T, progress≈1 so w_t≈w1 - b*(w1-w2).
        // - If b=1, this becomes w2.
        double wt = w1 - b * (w1 - w2) * progress;

        // Keep the result between w1 and w2 so it never overshoots (for ex., when b>1).
        double lo = Math.min(w1, w2);
        double hi = Math.max(w1, w2);
        if (wt < lo) wt = lo;
        if (wt > hi) wt = hi;

        return wt;
    }

    /**
     * Compute the dynamic step-size factor c used to scale the random step component.
     *
     * This method should not mutate state; it just returns the scalar c for iteration t.
     *
     * It starts larger and shrinks as t grows, which means big exploratory moves early and small fine-tuning moves later.
     *
     * @param t current iteration (1-based recommended)
     * @param T maximum number of iterations (generations)
     * @param theta decay rate per dimension (e.g., 0.9)
     * @param D problem dimension (e.g., this.dimensions)
     * @return the dynamic step-size factor c for iteration t
     */
    public double computeDynamicStepFactor(int t, int T, double theta, int D) {

        // Quick safety check for invalid numbers.
        if (Double.isNaN(theta)) {
            return Double.NaN;
        }

        // - T must be at least 1.
        int Tmax = Math.max(1, T);

        // - t is clamped into [1, T].
        int tt   = Math.min(Math.max(1, t), Tmax);

        // - D (problem dimension) must not be negative.
        int dim  = Math.max(0, D);

        // "th" or theta controls how strongly the dimension D reduces the step size.
        double th = Math.max(0.0, Math.min(1.0, theta));

        // Compute c using the formula: c = theta^D * T * e^{ -t / T }
        double scaleDim = Math.pow(th, dim); // theta^D: if D is large and theta<1, this shrinks c.
        double decay    = Math.exp(-(double) tt / (double) Tmax); // e^{-t/T}: exponential decay from ~1 (early) to ~e^{-1} (at t=T).
        double c        = scaleDim * (double) Tmax * decay; // combined result to compute c

        // if the result is invalid or negative, return 0.
        if (!Double.isFinite(c) || c < 0) {
            c = 0.0;
        }
        return c;
    }

    /**
     * Extended Firefly Algorithm (EFA) attractiveness function with a minimum floor.
     *
     * In the baseline Firefly Algorithm (Yang, 2009), the attractiveness is defined as:
     *     β(r) = β0 * exp(-γ * r^2)
     * which decays exponentially with distance r.
     *
     * However, for large r, this value can approach zero, meaning distant fireflies
     * stop influencing each other. To prevent this "vanishing attractiveness" issue,
     * we enforce a minimum attractiveness floor βmin:
     *     β(r) = max(β0 * exp(-γ * r^2), βmin)
     *
     * This ensures that even at large distances, fireflies maintain at least some
     * influence on one another, preserving exploration in the search space.
     *
     * @param r       distance between fireflies i and j (non-negative)
     * @param gamma   light absorption coefficient (γ)
     * @param beta0   base attractiveness at r = 0 (β0)
     * @param betaMin minimum attractiveness floor (e.g., 0.2)
     * @return        attractiveness value β(r) with floor applied
     */

    public double computeAttractivenessWithMin(double r, double gamma, double beta0, double betaMin) {
        double beta = beta0 * Math.exp(-gamma * r * r); // Baseline FA formula
        return Math.max(beta, betaMin); // Enforce minimum floor for EFA
    }

    private double clamp(double v, int d) {
        if (v < lowerBound[d]) return lowerBound[d];
        if (v > upperBound[d]) return upperBound[d];
        return v;
    }

    /**
     * Calculate attractiveness β(r) = β0 * exp(-γ * r^2).
     */
    @SuppressWarnings("unused")
    private double calculateAttractiveness(int i, int j) {
        double distance = euclideanDistance(fireflies[i], fireflies[j]);    // Baseline FA attractiveness (Yang 2009):
        return beta0 * Math.exp(-gamma * distance * distance);              // Currently unused, but kept for reference/comparison.
    }

    /**
     * Euclidean distance between two points.
     */
    private double euclideanDistance(double[] a, double[] b) {
        double sum = 0;
        for (int d = 0; d < dimensions; d++) {
            sum += (a[d] - b[d]) * (a[d] - b[d]);
        }
        return Math.sqrt(sum);
    }

    /**
     * Update the global best solution if a better one is found.
     */
    private void updateBest(double[] candidate, double value) {
        if (value < bestValue) {
            bestValue = value;
            bestSolution = Arrays.copyOf(candidate, dimensions);
        }
    }

    /**
     * Get the best solution found.
     */
    public double[] getBestSolution() {
        return bestSolution;
    }

    /**
     * Get the best objective value found.
     */
    public double getBestValue() {
        return bestValue;
    }

    /**
     * Print results.
     */
    public void printResult() {
        System.out.println("Best value = " + bestValue);
    }

    /**
     * Progress listener to receive per-iteration updates.
     */
    public void setProgressListener(ProgressListener listener) {
        this.progressListener = listener;
    }

    /**
     * Step listener to receive updates after each firefly update within a generation.
     */
    public void setStepListener(StepListener listener) {
        this.stepListener = listener;
    }
}
