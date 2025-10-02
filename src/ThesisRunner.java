import core.DataLoader;
import core.ExtendedFireflyAlgorithm;
import core.FlowAllocator;
import core.ObjectiveFunction;
import objectives.ThesisObjective;

public class ThesisRunner {
    public static void main(String[] args) {
        try {
            System.out.println(banner("Run Starting"));

            var data = DataLoader.load(
                java.nio.file.Path.of("data", "barangays.csv"),
                java.nio.file.Path.of("data", "classes.csv")
            );
            int Z = data.Z, C = data.C;
            int D = Z * C;

            double[] lower = new double[D];
            double[] upper = new double[D];
            for (int i = 0; i < Z; i++) {
                for (int c = 0; c < C; c++) {
                    int k = i * C + c;
                    lower[k] = 0.0;
                    double cap = Math.max(1.0, Math.min(data.supply[c], data.AC[i] + 200));
                    upper[k] = cap;
                }
            }

            // Prepare current per-class counts [C][Z] for distance penalty and flows
            double[][] currentPerClass = new double[C][Z];
            for (int i = 0; i < Z; i++) {
                if (C >= 1) currentPerClass[0][i] = data.sarCurrent[i];
                if (C >= 2) currentPerClass[1][i] = data.emsCurrent[i];
            }

            ObjectiveFunction thesisObj = new ThesisObjective(
                Z, C,
                data.r, data.f, data.E, data.AC,
                data.lambda, data.supply,
                1e-6, 10.0,
                null, 1.0,
                currentPerClass, data.lat, data.lon, 0.01 // 0.01 penalty per km of average movement
            );


            final int generations = 300; // How many generations to run and log
            final int precision = 12; // fixed-length decimals for logs and terminal
            final int iterFieldWidth = Integer.toString(generations).length();
            final String iterFmt = "Iter %" + iterFieldWidth + "d | Fitness Score (Maximization): %." + precision + "f%n";

            final StringBuilder iterationLog = new StringBuilder();
            iterationLog.append("=== Iteration log ===\n");

            // Buffer for adaptive metrics (CSV)
            final StringBuilder metricsCsv = new StringBuilder();
            metricsCsv.append("generation,w_t,c,avg_step,avg_beta,floored_beta_rate,moves_toward,random_walks\n");

            final StringBuilder objectiveBreakdownLog = new StringBuilder();
            objectiveBreakdownLog.append("=== Objective breakdown log ===\n");

            //Firefly Algorithm Parameters
            ExtendedFireflyAlgorithm fa = new ExtendedFireflyAlgorithm(
                thesisObj,
                data, //This part is added for Objective Function Filtering
                100,
                lower,
                upper,
                1.0,
                1.0,
                0.2,
                0.6,
                0.05,
                generations
            );

            // Tune gamma on the normalized scale: target beta(r0)=tau*beta0 at r0=1.0
            fa.tuneGammaByInfluenceRadius(1.0, 0.6);

            final StringBuilder reinitLog = new StringBuilder();
            reinitLog.append("=== Reinitialization Log ===\n");
            reinitLog.append("Iter | Reinitialized Fireflies\n");
            reinitLog.append("-----+------------------------\n");

            fa.setProgressListener((generation, bestX, reinitializedCount) -> {
                double[][] Aiter = new double[Z][C];
                int kk2 = 0;
                for (int i = 0; i < Z; i++) {
                    for (int c = 0; c < C; c++, kk2++) {
                        Aiter[i][c] = Math.max(0.0, bestX[kk2]);
                    }
                }
                // Apply same per-class repair as objective
                for (int c = 0; c < C; c++) {
                    double used = 0.0; for (int i = 0; i < Z; i++) used += Aiter[i][c];
                    double cap = data.supply[c];
                    if (used > cap + 1e-6) {
                        double scale = cap / (used + 1e-6);
                        for (int i = 0; i < Z; i++) Aiter[i][c] *= scale;
                    }
                }
                double fit = estimateFitness(Aiter, data, 1e-6);
                ObjectiveBreakdown breakdown = computeObjectiveComponents(Aiter, data, 1e-6);

                // Log every iteration to file buffer
                iterationLog.append(String.format(
                    java.util.Locale.US,
                    "Iter %d: Fitness Score (Maximization) = %." + precision + "f%n",
                    generation, fit
                ));

                objectiveBreakdownLog.append(String.format(
                    java.util.Locale.US,
                    "Iter %d: obj1=%.4f obj2=%.4f obj3=%.4f obj4=%.4f | fitness=%.12f%n",
                    generation,
                    breakdown.obj1,
                    breakdown.obj2,
                    breakdown.obj3,
                    breakdown.obj4,
                    breakdown.fitness
                ));

                // Print Fitness Score to terminal every 50 iterations
                if (generation % 50 == 0) {
                    System.out.printf(java.util.Locale.US, iterFmt, generation, fit);
                }

                // Optional: Count the number of times the firefly algorithm was reinitialized per iteration
                String logLine = String.format(
                    java.util.Locale.US,
                    "%4d | %d%n",
                    generation,
                    reinitializedCount
                );

                    // Append to reinit log buffer
                    reinitLog.append(logLine);

                    // Optional
                    // System.out.printf("Iter %d | Reinitialized %d fireflies%n", generation, reinitializedCount);


                // Append adaptive metrics row (CSV)
                metricsCsv.append(String.format(java.util.Locale.US,
                    "%d,%.8f,%.12e,%.8f,%.8f,%.6f,%d,%d\n",
                    generation,
                    fa.getCurrentInertia(),
                    fa.getCurrentStepFactor(),
                    fa.getLastAvgStep(),
                    fa.getLastAvgBeta(),
                    fa.getLastFlooredBetaRate(),
                    fa.getLastMovesTowardCount(),
                    fa.getLastRandomWalkCount()
                ));
            });

            fa.optimize();

            System.out.println(line());
            System.out.println();

            double[] x = fa.getBestSolution();
            double[][] A = new double[Z][C];
            int k = 0; for (int i = 0; i < Z; i++) for (int c = 0; c < C; c++, k++) A[i][c] = Math.max(0.0, x[k]);
            // Apply same per-class repair as objective for consistent reporting
            for (int c = 0; c < C; c++) {
                double used = 0.0; for (int i = 0; i < Z; i++) used += A[i][c];
                double cap = data.supply[c];
                if (used > cap + 1e-6) {
                    double scale = cap / (used + 1e-6);
                    for (int i = 0; i < Z; i++) A[i][c] *= scale;
                }
            }

            // Write outputs (flows and allocations to CSV files and iteration log to .log file)
            java.nio.file.Path flowsPath = java.nio.file.Path.of("out", "flows.csv");
            java.nio.file.Path allocsPath = java.nio.file.Path.of("out", "allocations.csv");
            java.nio.file.Path logPath = java.nio.file.Path.of("out", "iterations.log");
            // Added after rebase: paths for metrics and reinitialization logs
            java.nio.file.Path metricsPath = java.nio.file.Path.of("out", "adaptive_metrics.csv");
            java.nio.file.Path reinitLogPath = java.nio.file.Path.of("out", "reinit.log");
            java.nio.file.Path objectiveLogPath = java.nio.file.Path.of("out", "objective-breakdown.log");

            var flow = (data.lat != null && data.lon != null) ?
                FlowAllocator.allocate(A, currentPerClass, data.lat, data.lon) :
                FlowAllocator.allocate(A, currentPerClass);
            writeFlowsCsv(flow.flows, data, flowsPath);
            writeAllocationsCsv(A, data, allocsPath);

            double fitness = estimateFitness(A, data, 1e-6);
            double minimizedObjective = -(fitness) + estimateSupplyPenalty(A, data);

            // Printing Final Scores
            System.out.println(banner("Final Fitness Scores"));
            System.out.printf(java.util.Locale.US, "Fitness Score (Maximization): %." + precision + "f%n", fitness);
            System.out.printf(java.util.Locale.US, "Fitness Score (Minimization): %." + precision + "f%n", minimizedObjective);
            System.out.println(line());
            System.out.println();

            // Write full iteration log to a .log file
            try {
                java.nio.file.Files.createDirectories(logPath.getParent());
                java.nio.file.Files.writeString(logPath, iterationLog.toString(), java.nio.charset.StandardCharsets.UTF_8);
                java.nio.file.Files.writeString(metricsPath, metricsCsv.toString(), java.nio.charset.StandardCharsets.UTF_8);
                java.nio.file.Files.writeString(objectiveLogPath, objectiveBreakdownLog.toString(), java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception logEx) {
                System.err.println("Failed to write iteration log: " + logEx.getMessage());
            }

            try {
                java.nio.file.Files.createDirectories(reinitLogPath.getParent());
                java.nio.file.Files.writeString(
                    reinitLogPath,
                    reinitLog.toString(),
                    java.nio.charset.StandardCharsets.UTF_8
                );
            } catch (Exception logEx) {
                System.err.println("Failed to write reinitialization log: " + logEx.getMessage());
            }

            // Output Files Section
            System.out.println(banner("Output Files"));
            System.out.println("Wrote allocations CSV to: " + allocsPath.toString());
            System.out.println("Wrote flows CSV to: " + flowsPath.toString());
            System.out.println("Wrote iteration log to: " + logPath.toString());
            System.out.println("Wrote adaptive metrics CSV to: " + metricsPath.toString());
            System.out.println("Wrote reinitialization log to: " + reinitLogPath.toString());
            System.out.println("Wrote objective breakdown log to: " + objectiveLogPath.toString());
            System.out.println(line());
            System.out.println();

        } catch (Exception e) {
            System.err.println("ThesisRunner error: " + e.getMessage());
        }
    }

    private static void writeAllocationsCsv(double[][] A, core.DataLoader.Data data, java.nio.file.Path path) {
        try {
            java.nio.file.Files.createDirectories(path.getParent());
            StringBuilder sb = new StringBuilder();
            // Header
            sb.append("id,name");
            for (int c = 0; c < data.C; c++) sb.append(",").append(data.classNames[c]);
            sb.append(",total\n");
            for (int i = 0; i < data.Z; i++) {
                double total = 0.0;
                sb.append(escapeCsv(data.barangayIds[i])).append(",")
                  .append(escapeCsv(data.barangayNames[i]));
                for (int c = 0; c < data.C; c++) { sb.append(",").append((long)Math.rint(A[i][c])); total += A[i][c]; }
                sb.append(",").append((long)Math.rint(total)).append("\n");
            }
            java.nio.file.Files.writeString(path, sb.toString(), java.nio.charset.StandardCharsets.UTF_8);

        } catch (Exception e) {
            System.err.println("Failed to write allocations CSV: " + e.getMessage());
        }
    }

    private static void writeFlowsCsv(double[][][] flows, core.DataLoader.Data data, java.nio.file.Path path) {
        try {
            java.nio.file.Files.createDirectories(path.getParent());
            StringBuilder sb = new StringBuilder();
            // Header
            sb.append("class_id,class_name,from_id,from_name,to_id,to_name,amount\n");
            for (int c = 0; c < data.C; c++) {
                for (int from = 0; from < data.Z; from++) {
                    for (int to = 0; to < data.Z; to++) {
                        double amt = flows[c][from][to];
                        long units = Math.max(0L, Math.round(amt)); // integer persons
                        if (units > 0L) {
                            sb.append(escapeCsv(data.classIds[c])).append(",")
                              .append(escapeCsv(data.classNames[c])).append(",")
                              .append(escapeCsv(data.barangayIds[from])).append(",")
                              .append(escapeCsv(data.barangayNames[from])).append(",")
                              .append(escapeCsv(data.barangayIds[to])).append(",")
                              .append(escapeCsv(data.barangayNames[to])).append(",")
                              .append(units).append("\n");
                        }
                    }
                }
            }
            java.nio.file.Files.writeString(path, sb.toString(), java.nio.charset.StandardCharsets.UTF_8);
            // Removed per-file console print; grouped at end
        } catch (Exception e) {
            System.err.println("Failed to write flows CSV: " + e.getMessage());
        }
    }

    private static String escapeCsv(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"")) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    // Compute thesis fitness (without penalties) for reporting only
    private static double estimateFitness(double[][] A, core.DataLoader.Data data, double eps) {
        int Z = data.Z, C = data.C;
        double[] totalPerI = new double[Z];
        double P = 0.0;
        for (int i = 0; i < Z; i++) { double s = 0.0; for (int c = 0; c < C; c++) s += A[i][c]; totalPerI[i] = s; P += s; }
        double denomP = Math.max(P, eps);

        // Obj1 coverage
        int Cz = 0; for (int i = 0; i < Z; i++) if (totalPerI[i] > 0) Cz++;
        double obj1 = (double)Cz / (double)Z;

        // Obj2 prioritization
        double obj2sum = 0.0; for (int i = 0; i < Z; i++) { double logTerm = Math.log(1.0 + Math.max(0.0, data.r[i])); for (int c = 0; c < C; c++) obj2sum += A[i][c] * logTerm; }
        double obj2 = obj2sum / denomP;

        // Obj3 imbalance
        double mean = 0.0; for (double v : totalPerI) mean += v; mean /= Math.max(1, Z);
        double var = 0.0; for (double v : totalPerI) { double d = v - mean; var += d * d; }
        double std = Math.sqrt(var / Math.max(1, Z));
        double obj3 = std / (mean + eps);

        // Obj4 demand satisfaction
        double obj4sum = 0.0;
        for (int i = 0; i < Z; i++) {
            double Si = Math.max(0.0, data.r[i]) * Math.max(0.0, data.f[i]);
            for (int c = 0; c < C; c++) {
                double DiC = data.lambda[c] * (data.E[i] * Si) / (data.AC[i] + eps);
                double denom = Math.max(DiC, eps);
                double frac = Math.min(1.0, A[i][c] / denom);
                obj4sum += frac;
            }
        }
        double obj4 = obj4sum / (Z * C);
        return ThesisObjective.combineComponents(obj1, obj2, obj3, obj4);
    }

    private static double estimateSupplyPenalty(double[][] A, core.DataLoader.Data data) {
        int Z = data.Z, C = data.C;
        double wSupply = 10.0;
        double penalty = 0.0;
        for (int c = 0; c < C; c++) {
            double used = 0.0; for (int i = 0; i < Z; i++) used += A[i][c];
            double viol = Math.max(0.0, used - data.supply[c]);
            penalty += wSupply * viol * viol;
        }
        return penalty;
    }

    private static ObjectiveBreakdown computeObjectiveComponents(double[][] A, core.DataLoader.Data data, double eps) {
        int Z = data.Z, C = data.C;
        double[] totalPerI = new double[Z];
        double P = 0.0;
        for (int i = 0; i < Z; i++) {
            double s = 0.0;
            for (int c = 0; c < C; c++) s += A[i][c];
            totalPerI[i] = s;
            P += s;
        }
        double denomP = Math.max(P, eps);

        int Cz = 0;
        for (int i = 0; i < Z; i++) if (totalPerI[i] > 0) Cz++;
        double obj1 = (double) Cz / (double) Z;

        double obj2sum = 0.0;
        for (int i = 0; i < Z; i++) {
            double logTerm = Math.log(1.0 + Math.max(0.0, data.r[i]));
            for (int c = 0; c < C; c++) obj2sum += A[i][c] * logTerm;
        }
        double obj2 = obj2sum / denomP;

        double mean = 0.0; for (double v : totalPerI) mean += v; mean /= Math.max(1, Z);
        double var = 0.0; for (double v : totalPerI) { double d = v - mean; var += d * d; }
        double std = Math.sqrt(var / Math.max(1, Z));
        double obj3 = std / (mean + eps);

        double obj4sum = 0.0;
        for (int i = 0; i < Z; i++) {
            double Si = Math.max(0.0, data.r[i]) * Math.max(0.0, data.f[i]);
            for (int c = 0; c < C; c++) {
                double DiC = data.lambda[c] * (data.E[i] * Si) / (data.AC[i] + eps);
                double denom = Math.max(DiC, eps);
                double frac = Math.min(1.0, A[i][c] / denom);
                obj4sum += frac;
            }
        }
        double obj4 = obj4sum / (Z * C);

        double fitness = ThesisObjective.combineComponents(obj1, obj2, obj3, obj4);
        return new ObjectiveBreakdown(obj1, obj2, obj3, obj4, fitness);
    }

    // Banner Builder Width
    private static final int BANNER_WIDTH = 64;

    private static String banner(String label) {
        String text = " " + label.trim() + " ";
        int pad = Math.max(0, BANNER_WIDTH - text.length());
        int left = pad / 2;
        int right = pad - left;
        return "=".repeat(left) + text + "=".repeat(right);
    }

    private static String line() {
        return "=".repeat(BANNER_WIDTH);
    }

    private static final class ObjectiveBreakdown {
        final double obj1;
        final double obj2;
        final double obj3;
        final double obj4;
        final double fitness;

        ObjectiveBreakdown(double obj1, double obj2, double obj3, double obj4, double fitness) {
            this.obj1 = obj1;
            this.obj2 = obj2;
            this.obj3 = obj3;
            this.obj4 = obj4;
            this.fitness = fitness;
        }
    }
}
