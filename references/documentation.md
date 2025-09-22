# Extended Firefly Algorithm — Project Documentation

This repository implements an Extended Firefly Algorithm (EFA) tailored for the thesis allocation problem. It adds domain-oriented enhancements, diversity control, and dynamic self-adaptation atop a clean FA baseline, plus a production-oriented runner and CSV outputs for analysis.

Quick navigation

- 1. [Overview](#1-overview)
- 2. [Inputs and Outputs](#2-inputs-and-outputs)
- 3. [How to Build and Run](#3-how-to-build-and-run)
- 4. [Core Classes](#4-core-classes)
  - 4.1 [src/core/DataLoader.java](#41-srccoredataloaderjava)
  - 4.2 [src/core/ObjectiveFunction.java](#42-srccoreobjectivefunctionjava)
  - 4.3 [src/objectives/ThesisObjective.java](#43-srcobjectivesthesisobjectivejava)
  - 4.4 [src/core/ExtendedFireflyAlgorithm.java](#44-srccoreextendedfireflyalgorithmjava)
  - 4.5 [src/core/FlowAllocator.java](#45-srccoreflowallocatorjava)
  - 4.6 [src/ThesisRunner.java](#46-srcthesisrunnerjava)
- 5. [Adaptive Metrics and Schedules](#5-adaptive-metrics-and-schedules)
- 6. [Changelog from Baseline FA](#6-changelog-from-baseline-fa)
- 7. [Notable Changes from Baseline FA](#7-notable-changes-from-baseline-fa)

---

## 1. Overview

EFA is a population-based metaheuristic that iteratively moves “fireflies” (candidate solutions) toward brighter ones using an attractiveness function that decays with distance, enriched here with:

- Dynamic self-adaptation (DSAA): self-adaptive inertia `w_t`, dynamic step-size `c`, and attractiveness with a minimum floor `β_min`.
- Distance normalization: a normalized RMS distance keeps the attractiveness scale stable across dimensions and bound widths.
- Diversity control: selective random walks (including the best) and optional reinitialization logic to avoid premature convergence.
- Diagnostics: per-iteration metrics written to CSV for tuning and analysis.

All objectives in this codebase follow a minimization contract; the thesis fitness is reported (for readability) as a maximization score while the optimizer minimizes its negative plus penalties.

---

## 2. Inputs and Outputs

Inputs (under `data/`):

- `barangays.csv`: barangay-level attributes (ids, names, hazard, flood depth, exposure, adaptive capacity, optional coordinates and current SAR/EMS).
- `classes.csv`: class metadata (ids, names) and per-class supply and demand scaling (lambda).

Outputs (written under `out/` by `ThesisRunner`):

- `allocations.csv`: final per-barangay allocations with row totals.
- `flows.csv`: inter-barangay movement per class (from, to, amount).
- `iterations.log`: per-iteration fitness summary (maximization view).
- `adaptive_metrics.csv`: DSAA diagnostics per generation (`w_t`, `c`, `avg_step`, `avg_beta`, etc.).
- `reinit.log`: reinitialization counts per generation (diversity control, if enabled).
- `reinitialization.txt`: optional human-friendly reinit summary (printed if present).

---

## 3. How to Build and Run

From the repository root on Windows PowerShell, you can either use the provided script or compile manually.

Option A — use the script:

```powershell
# Run from repo root
.\run.ps1
```

Option B — compile and run manually:

```powershell
# Build all sources into bin/
Remove-Item -Recurse -Force .\bin -ErrorAction SilentlyContinue; New-Item -ItemType Directory -Force -Path .\bin | Out-Null
$files = Get-ChildItem -Recurse -Path .\src -Filter *.java | ForEach-Object { $_.FullName }
$javac = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/javac.exe' } else { 'C:/Program Files/Java/jdk-22/bin/javac.exe' }
& $javac -d .\bin -cp .\bin $files

# Run the runner
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'C:/Program Files/Java/jdk-22/bin/java.exe' }
& $java -cp ".\bin" ThesisRunner
```

The runner prints banners, final scores, and an “Output Files” section listing these paths.

---

## 4. Core Classes

### 4.1 src/core/DataLoader.java

- Class: `core.DataLoader` (utility)
  - Purpose: Central CSV ingestion for the thesis scenario.
  - Description: Reads barangays/classes CSVs, validates headers, tolerates optional columns, and derives missing fields into an immutable `Data` container. Guarantees consistent dimensions `Z`, `C` for downstream code.
- Class: `core.DataLoader.Data` (immutable)
  - Fields: `Z`, `C`, `barangayIds`, `barangayNames`, `r`, `f`, `E`, `AC`, `sarCurrent`, `emsCurrent`, `lat`, `lon`, `classIds`, `classNames`, `lambda`, `supply`.

### 4.2 src/core/ObjectiveFunction.java

- Class: `core.ObjectiveFunction` (abstract)
  - Method: `double evaluate(double[] x)` — minimization contract. Implementations should be pure and return finite values.

### 4.3 src/objectives/ThesisObjective.java

- Class: `objectives.ThesisObjective`
  - Purpose: Composite domain objective encouraging coverage, prioritization, balance, and demand satisfaction; penalizes supply violations and optionally average travel distance.
  - Construct with or without distance penalty:
    - Without distance: `ThesisObjective(Z, C, r, f, E, AC, lambda, supply, eps, wSupply, Ptarget, wBudget)`
    - With distance: `ThesisObjective(..., currentPerClass, lat, lon, wDistance)` (precomputes pairwise distances and estimates average km movement via a greedy matching heuristic).
  - `evaluate(x)`: reshapes `x`→`A[Z][C]`, clamps non-negativity, repairs per-class columns to respect supply, computes four components, adds penalties, and returns `-(fitness) + penalty` for minimization.

### 4.4 src/core/ExtendedFireflyAlgorithm.java

- Class: `core.ExtendedFireflyAlgorithm`
  - Purpose: Core optimizer implementing EFA with DSAA and diversity control.
  - Constructor:
    ```java
    ExtendedFireflyAlgorithm(
      ObjectiveFunction function,
      DataLoader.Data data,
      int numFireflies,
      double[] lowerBound,
      double[] upperBound,
      double gamma,
      double beta0,
      double betaMin,
      double alpha0,
      double alphaFinal,
      int generations)
    ```
  - Main methods:
    - `void optimize()` — runs the generations loop; computes schedules, moves or random-walks, applies optional diversity control, perturbs the best selectively, aggregates diagnostics, and notifies listeners.
    - `double[] getBestSolution()`, `double getBestValue()` — incumbent accessors.
    - Listeners: `setProgressListener(ProgressListener)`, `setStepListener(StepListener)`.
  - DSAA and helpers:
    - `double computeSelfAdaptiveInertiaWeight(int t, int T, double w1, double w2, double b)` — log-shaped decay from `w1`→`w2` (clamped), blending momentum and noise.
    - `double computeDynamicStepFactor(int t, int T, double theta, int D)` — dimension-aware step factor `c` with exponential decay and a small, decaying floor proportional to bound ranges.
    - `double computeAttractivenessWithMin(double r, double gamma, double beta0, double betaMin)` — `max(beta0*exp(-γ r²), β_min)`.
    - `void tuneGammaByInfluenceRadius(double r0, double tau)` — sets `γ = -ln(tau)/r0²` on the normalized scale; e.g., `r0=1, tau=0.6 → γ≈0.5108`.
    - `setGamma(double)`, `getGamma()` — explicit control/inspection of `γ`.
  - Movement and metrics:
    - Normalized RMS distance per axis w.r.t. bounds: `r = sqrt( (1/D) * Σ_d ((x_i[d] - x_j[d]) / (ub[d]-lb[d]))^2 )` keeps `r` ≈ O(1) across dimensions.
    - Inertia `w_t` scales noise; step-size `c` controls magnitude; β uses a floor `β_min`, and we track when the floor is hit.
    - Diagnostics per generation: `currentInertia`, `currentStepFactor`, `lastAvgStep`, `lastAvgBeta`, `lastFlooredBetaRate`, `lastMovesToward`, `lastRandomWalks`.

### 4.5 src/core/FlowAllocator.java

- Class: `core.FlowAllocator` (final)
  - Purpose: Translate final allocations into inter-barangay borrowing flows for reporting and movement penalty estimation.
  - Methods:
    - `static Result allocate(double[][] A, double[][] currentPerClass)` — index-order greedy matcher.
    - `static Result allocate(double[][] A, double[][] currentPerClass, double[] lat, double[] lon)` — nearest-source heuristic using haversine distances when coordinates are valid.
  - Class: `FlowAllocator.Result` — holds `flows[c][from][to]`.

### 4.6 src/ThesisRunner.java

- Class: `ThesisRunner`
  - Purpose: Production runner: constructs bounds and objective, configures EFA, logs adaptive metrics and reinitialization counts, writes outputs, and prints final scores.
  - Behavior:
    - Calls `fa.tuneGammaByInfluenceRadius(1.0, 0.6)` by default to set a reasonable γ on the normalized distance scale.
    - Writes: `allocations.csv`, `flows.csv`, `iterations.log`, `adaptive_metrics.csv`, `reinit.log`, and conditionally `reinitialization.txt`.
    - Prints an “Output Files” section listing these paths; the gamma tuning message is suppressed in terminal output for brevity.

---

## 5. Adaptive Metrics and Schedules

The runner writes `out/adaptive_metrics.csv` with columns:

- `generation`: iteration index (1..T).
- `w_t`: current self-adaptive inertia; starts higher (exploration), decays toward lower (exploitation).
- `c`: dynamic step factor; dimension-aware magnitude of exploratory noise with exponential decay and a small decaying floor.
- `avg_step`: average step size this generation (RMS over dimensions), across both attraction moves and random walks.
- `avg_beta`: average attractiveness used on move-toward steps; if no such moves occurred this gen, it is 0 (no data).
- `floored_beta_rate`: fraction of move-toward steps where `β(r)` hit the floor `β_min`.
- `moves_toward`: count of attraction-based updates.
- `random_walks`: count of random-walk updates (including the best’s selective walk).

Key formulas:

- Normalized RMS distance: `r = sqrt( (1/D) * Σ_d ((x_i[d] - x_j[d]) / (ub[d]-lb[d]))^2 )`.
- Attractiveness with floor: `β(r) = max( β0 * exp(-γ r²), β_min )`.
- Gamma from influence radius: `γ = -ln(τ) / r0²`, where `β(r0) = τ β0` on the normalized scale.
- Inertia schedule `w_t`: log-shaped decay from `w1` to `w2` controlled by `b`.
- Step-size factor `c`: dimension-compensated from base `θ`, with exponential decay in `t/T` and a small decaying floor.

Usage tips:

- If `floored_beta_rate ≈ 1` early, lower `γ` or increase `r0` in the tuner.
- Consider early stopping when `moves_toward` hits 0 for several consecutive generations and `avg_step` falls below a small ε.

---

## 6. Changelog from Baseline FA

- Added DSAA: self-adaptive inertia `w_t`, dynamic step-size `c`, and floored attractiveness `β_min`.
- Switched to normalized RMS distance for stability across dimensions and bound scales.
- Introduced `tuneGammaByInfluenceRadius(r0, τ)` for interpretable γ selection.
- Added diversity control via selective random walks and optional reinitialization.
- Expanded diagnostics and outputs: `adaptive_metrics.csv`, `reinit.log`, and optional human-readable reinit summary.
- Production runner (`ThesisRunner`) with clear banners, final score reporting, and grouped output listing.

---

## 7. Notable Changes from Baseline FA

This project introduces three key modifications beyond a classic Firefly Algorithm:

1. Objective Function Filtering

- What: We incorporate feasibility filtering into the optimization loop so candidates that violate domain rules are either discarded or penalized.
- Where: Integrate with the objective via `ObjectiveFunction.evaluate(x)` and helper logic; see `ThesisObjective` (penalties) and optional feasibility helpers like a `DomainConstraintEvaluator` for rule checks (e.g., no-flood zones must have zero allocation, minimum retention per flood band).
- Why: Keeps the search focused on meaningful, domain-consistent allocations and avoids wasting iterations on obviously invalid solutions.

2. Use of Hamming Distance (Diversity Control)

- What: A Hamming-distance-based reinitialization (or near-binary difference measure over discretized decisions) can be applied to maintain population diversity when individuals become too similar.
- Where: Implemented inside the EFA loop (see `ExtendedFireflyAlgorithm` diversity/reinit logic and `reinit.log` output). The threshold can decay over generations to gradually tighten diversity expectations.
- Why: Prevents premature convergence by refreshing overly similar fireflies, encouraging exploration of new regions of the search space.

3. Dynamic Self-Adaptive Adjustment (DSAA)

- What: Three adaptive mechanisms govern movement:
  - Self-adaptive inertia `w_t` (log-shaped schedule) to balance momentum vs. noise.
  - Dynamic step factor `c` (dimension-aware with exponential decay and a decaying floor) to scale exploratory moves.
  - Attractiveness floor `β_min` with `β(r)=max(β0·exp(-γ r²), β_min)` to preserve a minimum attraction at large distances or late stages.
- Where: See `ExtendedFireflyAlgorithm` methods `computeSelfAdaptiveInertiaWeight`, `computeDynamicStepFactor`, and `computeAttractivenessWithMin`; metrics are captured in `adaptive_metrics.csv`.
- Why: Improves early exploration and late exploitation stability, yielding smoother convergence and more interpretable tuning through the influence-radius-based γ selection.

Notes and Guidance

- Determinism: The implementation uses `Math.random()`.
- Bounds: EFA clamps every coordinate after updates to remain within `[lower, upper]`.
- Objectives: Implement `ObjectiveFunction.evaluate(x)` for new problems; return a minimized scalar (use negatives for maximization-style scores).
- CSV inputs: `DataLoader` assumes simple CSV formatting; if inputs contain embedded commas/quotes, upgrade the parser accordingly.
