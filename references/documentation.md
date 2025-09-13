# Baseline Firefly Algorithm — Source Documentation (Per-file, Classes and Methods)

Quick navigation

- 1. [src/core/DataLoader.java](#1-srccoredataloaderjava)
- 2. [src/core/f_xj.java](#2-srccoref_xjjava)
- 3. [src/core/ObjectiveFunction.java](#3-srccoreobjectivefunctionjava)
- 4. [src/core/FireflyAlgorithm.java](#4-srccorefireflyalgorithmjava)
- 5. [src/core/FireflyOriginal.java](#5-srccorefireflyoriginaljava)
- 6. [src/core/FlowAllocator.java](#6-srccoreflowallocatorjava)
- 7. [src/objectives/f1.java](#7-srcobjectivesf1java)
- 8. [src/objectives/f2.java](#8-srcobjectivesf2java)
- 9. [src/objectives/f11.java](#9-srcobjectivesf11java)
- 10. [src/objectives/oldf11.java](#10-srcobjectivesoldf11java)
- 11. [src/objectives/ThesisObjective.java](#11-srcobjectivesthesisobjectivejava)
- 12. [src/App.java](#12-srcappjava)
- 13. [src/ThesisRunner.java](#13-srcthesisrunnerjava)

---

## 1. src/core/DataLoader.java

- Class: core.DataLoader (final, utility)

  - Purpose: Central CSV ingestion for the thesis scenario.
  - Description: Reads barangays and classes CSVs, validates required headers, tolerates optional columns, and derives missing fields into a coherent, numeric `Data` object suitable for optimization. Encapsulating this logic isolates parsing assumptions and prevents duplication across runners and objectives. It also guarantees array lengths and shapes (`Z`, `C`) are consistent for downstream code.
  - Methods:
    - `static Data load(Path barangaysCsv, Path classesCsv)`
      - Purpose: Load and normalize tabular inputs into a single immutable `Data` container.
      - Description: Reads UTF-8 files into memory (simple split by comma), extracts mandatory columns, maps hazard text to numeric `r`, computes exposure `E` by preference (explicit exposure else normalized population else `1.0`), estimates `AC` if missing (population-share of available totals), and infers current SAR/EMS if absent via hazard-based split ratios. It also accepts coordinates under either `lat/lon` or `latitude/longitude` for optional geospatial features. Returns arrays sized `Z` and `C` with consistent indexing. Complexity O(Z + C).
    - `private static String[] splitCsv(String line)`
      - Purpose: Naive comma split with trimming.
      - Description: Optimized for simple unquoted CSVs used here. It intentionally avoids full RFC 4180 compliance to remain lightweight; avoid embedded commas/quotes in input or replace with a robust parser if needed.
    - `private static int indexOf(String[] arr, String key)`
      - Purpose: Find required header column index or throw.
      - Description: Enforces schema presence early, failing fast with a helpful message so later numeric logic cannot silently misalign data.
    - `private static int indexOfOptional(String[] arr, String key)`
      - Purpose: Resolve optional header index.
      - Description: Enables progressive enhancement (e.g., coordinates and current class counts) without breaking baseline flows.
    - `private static String get(String[] row, int idx)`
      - Purpose: Safe cell fetch with bounds check.
      - Description: Prevents `IndexOutOfBounds` when rows are ragged; missing values become empty strings and are parsed accordingly.
    - `private static double[] toPrimitive(List<Double> list, double defVal)`
      - Purpose: Convert boxed `Double` lists into primitive arrays.
      - Description: Replaces nulls with defaults to eliminate null checks downstream and maintain dense numeric arrays for speed.
    - `private static Double parseDoubleNullable(String s)`
      - Purpose: Parse floating-point with null on blank/invalid.
      - Description: Preserves “missing” semantics so later derivations can detect absence and fill sensible defaults.
    - `private static double parseDoubleSafe(String s, double defVal)`
      - Purpose: Parse floating-point with a provided default.
      - Description: Reduces repetitive try/catch and improves readability for numeric columns of classes and barangays.
    - `private static double hazardTextToLevel(String t)`
      - Purpose: Normalize `hazard_level_text` into numeric `r` in [1,3].
      - Description: Converts qualitative categories (low, med, high) to calibrated numeric levels to participate in algebraic scoring.
    - `private static double[] hazardSplitRatios(double r)`
      - Purpose: Provide SAR/EMS composition when only `AC` total is known.
      - Description: Encodes policy-driven splits per hazard level (high 85/15, medium 75/25, low 65/35). Avoids zeros where realistic separation is expected and keeps flow computations meaningful.

- Class: core.DataLoader.Data (static final, immutable container)
  - Purpose: Typed snapshot of all normalized inputs.
  - Description: Aggregates per-barangay and per-class arrays to minimize argument plumbing and accidental mismatches. Immutability by final fields protects the integrity of inputs throughout optimization.
  - Fields:
    - `Z`, `C`: Sizes for barangays and classes. Anchor all array dimensions.
    - `barangayIds`, `barangayNames`: Stable identity and labels for CSV outputs and logs.
    - `r`, `f`, `E`, `AC`: Hazard level, flood depth, exposure, and adaptive capacity per barangay. `E` and `AC` may be derived for robustness.
    - `sarCurrent`, `emsCurrent`: Current per-barangay counts where present or approximated by hazard ratios when missing, enabling distance-aware penalties and post-run flow allocation.
    - `lat`, `lon`: Optional coordinates (degrees). `NaN` when unavailable; features that need them should detect this and disable gracefully.
    - `classIds`, `classNames`: Class metadata for reporting.
    - `lambda`, `supply`: Demand scaling and per-class total supply constraints.

---

## 2. src/core/f_xj.java

- Class: core.f_xj (abstract)
  - Purpose: Legacy objective interface.
  - Description: Preserved to support the original Firefly algorithm variant without changing its call sites. Facilitates A/B comparisons between the legacy and modern implementations on identical objective formulas.
  - Methods:
    - `abstract double func(double[] x)`
      - Purpose: Compute the scalar objective value at the decision vector `x`.
      - Description: Contract for legacy objectives; implementations must be stateless and pure for correctness.

---

## 3. src/core/ObjectiveFunction.java

- Class: core.ObjectiveFunction (abstract)
  - Purpose: Modern objective interface for the refactored algorithm.
  - Description: Unifies all new objectives under a simple `evaluate` contract. Encourages pure functions to guarantee deterministic evaluations given `x`, enabling repeatable comparisons and easier testing.
  - Methods:
    - `abstract double evaluate(double[] x)`
      - Purpose: Return the scalar objective value at `x` (lower is better).
      - Description: Implementations should avoid side effects and throw only on programmer errors; numeric robustness (finite outputs) is recommended to keep the optimizer stable.

---

## 4. src/core/FireflyAlgorithm.java

- Class: core.FireflyAlgorithm
  - Purpose: Modern Firefly Algorithm (minimization) with tunable parameters and callbacks for observability.
  - Description: Implements population-based metaheuristic search where less-bright individuals move toward brighter ones under a distance-decaying attractiveness and per-coordinate random walk. Adds a selective random perturbation of the incumbent best to escape stagnation. Enforces variable bounds after every step to maintain feasibility. Exposes iteration- and step-level hooks for logging and UI. Complexity roughly O(generations × numFireflies² × dimensions).
  - Methods:
    - `FireflyAlgorithm(ObjectiveFunction function, int numFireflies, double[] lowerBound, double[] upperBound, double gamma, double beta0, double alpha0, double alphaFinal, int generations)`
      - Purpose: Configure algorithm and seed the initial population.
      - Description: Copies bounds defensively, initializes positions uniformly within `[lower, upper]`, evaluates initial brightness, and captures the best. Stores alpha schedule endpoints for later decay. The constructor does not run optimization, keeping lifecycle explicit (call `optimize`).
    - `void optimize()`
      - Purpose: Execute all generations of the algorithm.
      - Description: For each generation, iterates over all pairs `(i, j)`; if firefly `j` is brighter (lower objective) than `i`, `i` moves toward `j` via attraction plus noise, else `i` performs a random walk. After updating `i`, its brightness is re-evaluated and potentially updates the global best. A selective `randomWalkBest` (accept if better) perturbs the incumbent. Alpha decays exponentially toward `alphaFinal` via `alpha = alphaFinal + (alpha0 - alphaFinal) * exp(-0.1 * gen)`. `ProgressListener` is notified once per generation; `StepListener` is called after each firefly update for high-frequency instrumentation. Bound constraints are enforced on every write via `clamp` to avoid drift. Terminates after the configured number of generations.
    - `double[] getBestSolution()`
      - Purpose: Retrieve the current incumbent decision vector.
      - Description: Returned array is the algorithm’s copy; callers can read it without affecting internal state. Use to decode domain matrices (e.g., thesis allocation `A`).
    - `double getBestValue()`
      - Purpose: Retrieve the objective value of the incumbent.
      - Description: Useful for regression tests, convergence checks, and reporting.
    - `void printResult()`
      - Purpose: Convenience printing of the best objective value.
      - Description: Minimal output for quick demos where structured logging is unnecessary.
    - `void setProgressListener(ProgressListener listener)`
      - Purpose: Subscribe to per-generation updates.
      - Description: Enables decoupled logging, charts, or stopping logic. Listener receives a defensive copy of the current best to avoid shared-state bugs.
    - `void setStepListener(StepListener listener)`
      - Purpose: Subscribe to high-frequency updates after each firefly change.
      - Description: Facilitates fine-grained telemetry or educational visualizations. Be mindful of performance overhead in heavy listeners.
    - `private void initializePopulation(double[] lowerBound, double[] upperBound)`
      - Purpose: Randomly place fireflies within bounds and evaluate brightness.
      - Description: Seeds diversity and establishes a baseline best; clamps all positions to guard against numeric drift at sampling edges.
    - `private void moveFirefly(int i, int j)`
      - Purpose: Move firefly `i` toward `j` according to `β(r)`.
      - Description: Implements `x_i ← x_i + β (x_j - x_i) + alpha * U(-0.5, 0.5)` per dimension, then clamps to bounds. Encourages exploitation of better regions while keeping exploratory jitter. Here `β(r) = beta0 * exp(-gamma * r²)`.
    - `private void randomWalk(int i)`
      - Purpose: Explore locally when no better neighbor is available.
      - Description: Adds symmetric noise `alpha * U(-0.5, 0.5)` to each coordinate with immediate bound enforcement. Maintains ergodicity and helps escape poor localities.
    - `private void randomWalkBest()`
      - Purpose: Try improving the incumbent with a selective perturbation.
      - Description: Creates a candidate by jittering the `bestSolution`, evaluates it, and adopts only if strictly better. This avoids guaranteed deterioration common in unconditional perturbations while still injecting diversity near the incumbent.
    - `private double clamp(double v, int d)`
      - Purpose: Enforce `[lower, upper]` on dimension `d`.
      - Description: Guarantees feasibility after every update, critical for constrained objectives and to avoid NaN cascades in evaluators relying on bounds.
    - `private double calculateAttractiveness(int i, int j)`
      - Purpose: Compute `β(r) = beta0 * exp(-gamma * r²)`.
      - Description: Exponential decay balances exploration vs. exploitation. Larger `gamma` reduces long-range attraction, focusing search locally.
    - `private double euclideanDistance(double[] a, double[] b)`
      - Purpose: Compute L2 distance between two points.
      - Description: The metric driving attractiveness; can be swapped for problem-aware metrics in extensions.
    - `private void updateBest(double[] candidate, double value)`
      - Purpose: Maintain global incumbent state.
      - Description: Copies the candidate vector when it improves `bestValue` to avoid external mutation; ensures that listeners and callers see a stable snapshot.
  - Interfaces:
    - interface `ProgressListener`
      - Purpose: Observe per-generation progress.
      - Description: Decouples algorithm from logging or UI code paths.
      - Methods:
        - `void onIteration(int generation, double[] bestSolution)`
          - Purpose: Provide generation index and a snapshot of the best solution.
          - Description: Supports custom metrics, live plots, or adaptive stopping.
    - interface `StepListener`
      - Purpose: Observe per-step changes during a generation.
      - Description: Useful for detailed diagnostics or animations; use sparingly in heavy runs.
      - Methods:
        - `void onStep(double[] bestSolution)`
          - Purpose: Provide a snapshot after each firefly update.
          - Description: Enables high-frequency analyses (e.g., stability checks).

---

## 5. src/core/FireflyOriginal.java

- Class: core.FireflyOriginal
  - Purpose: Legacy FA variant using `f_xj` to preserve original behavior for comparison.
  - Description: Implements the older movement rule where attractiveness uses intensity and decays with `1 + gamma * d²` rather than exponential `β(r)`. The constructor immediately runs the optimization (side effect), mirroring historical usage patterns. There is no explicit clamping after updates, so positions can drift outside initialization bounds; use bounded objectives or wrap in validation for safety. Good for baseline comparisons and ablation studies of algorithmic design choices.
  - Methods:
    - `FireflyOriginal(f_xj function, int numFireflies, double[] lowerBound, double[] upperBound, double gamma, double alpha0, double alphan, int generations)`
      - Purpose: Construct and immediately execute optimization.
      - Description: Initializes population within bounds, evaluates intensities, sets initial alpha, then runs all generations in `runOptimization`. Immediate execution matches original style but makes lifecycle less explicit than the modern variant.
    - `double[] getXmin()`
      - Purpose: Return the best position found.
      - Description: Copy of `xmin` for downstream decoding and reporting.
    - `double getYmin()`
      - Purpose: Return the incumbent objective value.
      - Description: Comparable to modern `getBestValue` for benchmarks.
    - `void printResult()`
      - Purpose: Print legacy summary of the result.
      - Description: Convenience output to console for quick runs.
    - `private void initializePopulation(double[] lowerBound, double[] upperBound)`
      - Purpose: Seed fireflies and compute initial intensities.
      - Description: Samples uniformly within `[lower, upper]` and finds the initial best. Unlike the modern algorithm, this method only enforces bounds at initialization; later steps do not clamp coordinates.
    - `private void runOptimization()`
      - Purpose: Execute the legacy FA loop for the configured number of generations.
      - Description: For each `i`, compares `fi` and `fj`; if `fi < fj`, moves `i` toward `j` by `(1 - beta) * xi + beta * xj + alpha * U(-0.5, 0.5)`, else performs a random walk. Updates intensity and best after each `i`. Applies a random walk to the best firefly every generation regardless of improvement. Alpha decays exponentially from `alpha0` toward `alphan` via `alpha = alphan + (alpha0 - alphan) * exp(-0.1 * gen)`. Records best value per generation in `BEST`. Attractiveness uses `intensity[i] / (1 + gamma * d²)`, which can be sensitive to stale intensity values; this mirrors the original behavior for authenticity.
    - `private double distance(int i, int j)`
      - Purpose: Compute Euclidean distance between two fireflies.
      - Description: Distance metric in the attractiveness rule.
    - `private double attractiveness(int i, int j)`
      - Purpose: Compute legacy attractiveness as `intensity[i] / (1 + gamma * d²)`.
      - Description: Simpler decay than exponential; emphasizes near neighbors. Uses current cached intensity of `i`, not recomputed on-the-fly, preserving original design trade-offs.
  - Fields notes:
    - Alpha schedule: `alpha = alphan + (alpha0 - alphan) * exp(-0.1 * gen)`.
    - `BEST` array records best value per generation for offline analysis.

---

## 6. src/core/FlowAllocator.java

- Class: core.FlowAllocator (final)
  - Purpose: Translate target allocations into inter-barangay borrowing flows for reporting and distance-aware penalties.
  - Description: Provides two greedy allocators: a distance-agnostic index-order matcher and a distance-aware nearest-source matcher using haversine distances. Both are simple heuristics designed for clarity and speed, not guaranteed optimality. Output structure `flows[c][from][to]` captures movement per class. Complexity about O(C × Z²).
  - Methods:
    - `static Result allocate(double[][] A, double[][] currentPerClass)`
      - Purpose: Produce flows without considering spatial distances.
      - Description: For each class, builds per-barangay deficit (target minus current) and surplus (current minus target), then iteratively matches the next available surplus to the next deficit in index order until either is exhausted. Deterministic and fast; good baseline where geography is irrelevant or missing.
    - `static Result allocate(double[][] A, double[][] currentPerClass, double[] lat, double[] lon)`
      - Purpose: Produce flows preferring nearest donors to large deficits.
      - Description: Validates coordinates and falls back to distance-agnostic when invalid. Precomputes pairwise distances using haversine and repeatedly selects the largest remaining deficit, matching it with the nearest surplus. This heuristic reduces average travel but does not guarantee a global optimum. Useful for realistic movement penalties and planning.
    - `private static double haversineKm(double lat1, double lon1, double lat2, double lon2)`
      - Purpose: Compute great-circle distance (km) between two points.
      - Description: Uses the mean Earth radius (6371.0088 km). Stable and sufficient for intra-regional flows.
- Class: core.FlowAllocator.Result (static)
  - Purpose: Container for flow tensors per class.
  - Description: Holds `flows[c][from][to]` for downstream CSV writing or analytics. Immutable reference to the created array.

---

## 7. src/objectives/f1.java

- Class: objectives.f1 (Goldstein-Price)
  - Purpose: 2D benchmark objective for optimizer validation.
  - Description: Highly multimodal with steep valleys and many local minima; stresses exploration and exploitation balance. Serves as a quick smoke test of algorithmic correctness and parameter sensitivity.
  - Methods:
    - `double evaluate(double[] x)`
      - Purpose: Return Goldstein-Price value at `x`.
      - Description: Deterministic, pure computation meant for minimization; expected domain is roughly `[-2, 2]^2` though not enforced by the function itself.

---

## 8. src/objectives/f2.java

- Class: objectives.f2 (Beale)
  - Purpose: 2D non-convex benchmark with flat regions and narrow valleys.
  - Description: Tests ability to navigate plateaus and align onto curved basins. Provides a contrasting landscape to Goldstein-Price.
  - Methods:
    - `double evaluate(double[] x)`
      - Purpose: Return Beale function value at `x`.
      - Description: Minimization objective with global optimum at `(3, 0.5)`; domain commonly `[-4.5, 4.5]^2`.

---

## 9. src/objectives/f11.java

- Class: objectives.f11 (Griewank)
  - Purpose: Scalable high-dimensional benchmark with many local minima.
  - Description: Smooth and separable in the sum term, non-separable in the product term; challenges the algorithm in 30D runs to test scalability and stability of parameter schedules.
  - Methods:
    - `double evaluate(double[] x)`
      - Purpose: Return Griewank value at `x` for minimization.
      - Description: Pure function; global optimum at the zero vector; typical domain `[-5.12, 5.12]^m`.

---

## 10. src/objectives/oldf11.java

- Class: objectives.oldf11 (Griewank, legacy)
  - Purpose: Legacy-interface version of Griewank for `FireflyOriginal`.
  - Description: Enables direct apples-to-apples comparisons of algorithm variants on identical landscapes.
  - Methods:
    - `double func(double[] x)`
      - Purpose: Return Griewank value at `x`.
      - Description: Same formula as modern `f11` but uses the legacy method name.

---

## 11. src/objectives/ThesisObjective.java

- Class: objectives.ThesisObjective
  - Purpose: Domain objective that encourages coverage, prioritization, balance, and demand satisfaction, while penalizing supply violations and optionally average movement distance.
  - Description: Accepts raw decision vector `x` of length `Z * C`, reshapes to `A[Z][C]`, clamps non-negativity, and repairs per-class totals to respect supply via column scaling. Computes composite fitness `fitness = obj1 + obj2 - obj3 + obj4`, where `obj1` is coverage ratio, `obj2` weights allocations by hazard, `obj3` penalizes imbalance via std/mean, and `obj4` estimates demand satisfaction using `lambda`, exposure, hazard, flood depth, and adaptive capacity. Adds penalties for supply violations, optional total budget target, and optional average kilometer movement (via a greedy nearest matching against `currentPerClass`). Returns negative fitness plus penalties so the algorithm can minimize. Guards against non-finite results.
  - Methods:
    - `ThesisObjective(Z, C, r, f, E, AC, lambda, supply, eps, wSupply, Ptarget, wBudget)`
      - Purpose: Construct objective without distance penalty.
      - Description: Minimal settings for pure allocation optimization; enables straightforward experiments and faster evaluations.
    - `ThesisObjective(Z, C, r, f, E, AC, lambda, supply, eps, wSupply, Ptarget, wBudget, currentPerClass, lat, lon, wDistance)`
      - Purpose: Construct objective with distance-aware penalty.
      - Description: Precomputes pairwise distances when inputs are valid. Encourages localized allocations by penalizing average movement (km) between current and target distributions.
    - `double evaluate(double[] x)`
      - Purpose: Return minimized scalar score for `x`.
      - Description: Reconstructs `A`, repairs supply per class, computes four fitness components, adds penalties, and returns `-(fitness) + penalty`. Includes internal greedy matching to estimate average km moved when enabled, mirroring `FlowAllocator`’s approach. Complexity roughly O(Z × C + Z log Z) per class for the distance part due to greedy matching loops.

---

## 12. src/App.java

- Class: App
  - Purpose: Minimal driver to demonstrate and sanity-check algorithms and objectives.
  - Description: Runs small experiments for Goldstein-Price, Beale, and Griewank with predefined bounds and parameters. Includes a commented `thesisProblem` method that shows end-to-end usage (loading data, building objective, running optimization, decoding the result, and computing flows).
  - Methods:
    - `public static void main(String[] args)`
      - Purpose: Entry point to run benchmark demos.
      - Description: Sequentially executes `goldsteinPrice`, `beale`, `griewank`, and `griewankOld` runs for quick verification.
    - `static void goldsteinPrice()`
      - Purpose: Demonstrate FA on a 2D multimodal landscape.
      - Description: Configures bounds, constructs objective, runs FA, and prints the best result. Shows typical parameter choices.
    - `static void beale()`
      - Purpose: Demonstrate FA on Beale’s function.
      - Description: Similar structure to `goldsteinPrice`, stressing different exploration patterns.
    - `static void griewank()`
      - Purpose: Demonstrate FA on 30D Griewank using the modern interface.
      - Description: Tests scalability and stability under higher dimensionality.
    - `static void griewankOld()`
      - Purpose: Demonstrate the legacy FA on Griewank.
      - Description: Enables comparative analysis of convergence and final values.
    - `static void thesisProblem()`
      - Purpose: End-to-end thesis example (not called by default).
      - Description: Loads CSVs, builds bounds for `x`, constructs `ThesisObjective` with distance penalty, runs FA, decodes best to `A`, computes flows, and prints simple summaries. Serves as a template for real experiments.

---

## 13. src/ThesisRunner.java

- Class: ThesisRunner
  - Purpose: Production-oriented runner that logs per-iteration fitness, writes final allocations and flows to CSV, and persists an iterations log.
  - Description: Orchestrates data loading, bounds creation, objective construction (with distance penalty), FA configuration, iteration logging via `ProgressListener`, final decoding and repair of `A`, flow computation, and file outputs. Provides utilities for CSV escaping and analytic recomputation of raw fitness and supply penalty for reporting.
  - Methods:
    - `public static void main(String[] args)`
      - Purpose: Execute a full, logged optimization run and write outputs.
      - Description: Main experiment harness; prints banners and summaries for clarity in CLI environments.
    - `private static void writeAllocationsCsv(double[][] A, DataLoader.Data data, Path path)`
      - Purpose: Save final per-barangay allocations as CSV with per-row totals.
      - Description: Applies simple integer rounding for readability; escapes text fields for CSV compliance.
    - `private static void writeFlowsCsv(double[][][] flows, DataLoader.Data data, Path path)`
      - Purpose: Save class-wise flows as CSV (from, to, amount).
      - Description: Rounds amounts to integer persons for reporting; omits zeros to keep files compact.
    - `private static String escapeCsv(String s)`
      - Purpose: Quote cells that contain special characters.
      - Description: Escapes quotes and wraps in double quotes when needed.
    - `private static double estimateFitness(double[][] A, DataLoader.Data data, double eps)`
      - Purpose: Recompute the raw fitness (without penalties) for reporting.
      - Description: Mirrors `ThesisObjective`’s four components to display a maximization score alongside the minimized objective value.
    - `private static double estimateSupplyPenalty(double[][] A, DataLoader.Data data)`
      - Purpose: Recompute supply penalty for minimized metric reporting.
      - Description: Uses the same weight as the objective to ensure consistency between logs and final scores.
    - `private static String banner(String label)`
      - Purpose: Render labeled console banners.
      - Description: Improves readability of run phases in console logs.
    - `private static String line()`
      - Purpose: Render a horizontal divider.
      - Description: Used between sections for visual separation.

---

Notes and Guidance

- Determinism: All stochastic parts use `Math.random()`.
- Bounds: The modern algorithm enforces bounds after every update; the legacy algorithm does not, beyond initialization.
- Objectives: All included objectives are defined for minimization. To maximize a score, return its negative or add penalties so the minimum corresponds to the desired optimum.
- CSV inputs: `DataLoader` assumes simple, non-quoted CSV; enhance the parser if inputs contain embedded commas or quotes.
  - private static String line()
    - Purpose: Print a horizontal divider.
    - Description: Groups console output visually.
  - Fields:
    - private static final int BANNER_WIDTH
      - Purpose: Control banner width.
      - Description: Centralizes console formatting parameter.
- Bounds: Dimensions of lower/upper must match the objective vector length.
- CSV parsing: Basic splitter; avoid quoted commas or enhance parser if needed.
