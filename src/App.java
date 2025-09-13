// Main runner to test the Firefly Algorithm on benchmark functions
// (Goldstein-Price, Beale, Griewank) and the thesis problem.

import core.DataLoader;
import core.FireflyAlgorithm;
import core.FireflyOriginal;
import core.FlowAllocator;
import core.ObjectiveFunction;
import core.f_xj;
import objectives.ThesisObjective;
import objectives.f1;
import objectives.f11;
import objectives.f2;
import objectives.oldf11;

public class App {
    public static void main(String[] args) {
        goldsteinPrice();
        beale();
        griewank();
        griewankOld();
    }

    public static void goldsteinPrice() {
        ObjectiveFunction goldsteinPrice = new f1();

        double[] lowerBound = {-2.0, -2.0};
        double[] upperBound = { 2.0,  2.0};

        FireflyAlgorithm fa = new FireflyAlgorithm(
                goldsteinPrice,
                25,
                lowerBound,
                upperBound,
                1.0,
                1.0,
                0.5,
                0.1,
                200
        );


        fa.optimize();
        System.out.println("=== Goldstein-Price Test ===");
        fa.printResult();
        System.out.println();
    }

    public static void beale() {
        ObjectiveFunction beale = new f2();

        double[] lowerBound = {-4.5, -4.5};
        double[] upperBound = {4.5, 4.5};

        FireflyAlgorithm fa = new FireflyAlgorithm(
                beale,
                10,
                lowerBound,
                upperBound,
                1.0,
                1.0,
                0.2,
                0.001,
                5000
        );

        fa.optimize();
        System.out.println("=== Beale Test ===");
        fa.printResult();
        System.out.println();
    }

    public static void griewank() {
        ObjectiveFunction griewank = new f11();
            //  f34 Rastrigin (???)
            double[] lowerBound = { -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12 };
            double[] upperBound = { 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12 };

        FireflyAlgorithm fa = new FireflyAlgorithm(
                griewank,
                10,
                lowerBound,
                upperBound,
                1.0,
                1.0,
                0.2,
                0.001,
                5000
        );

        fa.optimize();
        System.out.println("=== Griewank Test ===");
        fa.printResult();
        System.out.println();
    }

    public static void griewankOld() {
        f_xj griewank = new oldf11();
            //  f34 Rastrigin (???)
            double[] lowerBound = { -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12, -5.12 };
            double[] upperBound = { 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12, 5.12 };

        FireflyOriginal fa = new FireflyOriginal(
                griewank,
                10,
                lowerBound,
                upperBound,
                1.0,
                0.2,
                0.001,
                5000
        );

        System.out.println("=== Griewank Test [OLD] ===");
        fa.printResult();
        System.out.println();
    }

    // Runner for the thesis problem (kept separate; not called from main by default)
    public static void thesisProblem() {
        try {
            var data = DataLoader.load(
                java.nio.file.Path.of("data", "barangays.csv"),
                java.nio.file.Path.of("data", "classes.csv")
            );

            int Z = data.Z, C = data.C;
            int D = Z * C;

            // Bounds: non-negative, upper cap per variable to a reasonable range (e.g., per-class supply)
            double[] lower = new double[D];
            double[] upper = new double[D];
            for (int i = 0; i < Z; i++) {
                for (int c = 0; c < C; c++) {
                    int k = i * C + c;
                    lower[k] = 0.0;
                    // cap each variable to min(supply[c], AC[i] + average need)
                    double cap = Math.max(1.0, Math.min(data.supply[c], data.AC[i] + 500));
                    upper[k] = cap;
                }
            }
            double eps = 1e-6;
            double wSupply = 10.0; // stronger penalty for supply excess
            Double Ptarget = null; // no global budget target for now
            double wBudget = 1.0;
            // Prepare current per-class counts for distance-aware objective and flows
            double[][] currentPerClass = new double[C][Z];
            for (int i = 0; i < Z; i++) {
                if (C >= 1) currentPerClass[0][i] = data.sarCurrent[i];
                if (C >= 2) currentPerClass[1][i] = data.emsCurrent[i];
            }
            ObjectiveFunction thesisObj = new ThesisObjective(
                Z, C,
                data.r, data.f, data.E, data.AC,
                data.lambda, data.supply,
                eps, wSupply,
                Ptarget, wBudget,
                currentPerClass, data.lat, data.lon, 0.01
            );
            FireflyAlgorithm fa = new FireflyAlgorithm(
                thesisObj,
                40,          // population
                lower,
                upper,
                1.0,         // gamma
                1.0,         // beta0
                0.6,         // alpha0
                0.05,        // alphaFinal
                3000         // generations
            );

            fa.optimize();
            System.out.println("=== Thesis Problem ===");
            fa.printResult();

            // Decode A and produce borrowing flows
            double[] x = fa.getBestSolution();
            double[][] A = new double[Z][C];
            int k = 0; for (int i = 0; i < Z; i++) for (int c = 0; c < C; c++, k++) A[i][c] = Math.max(0.0, Math.rint(x[k]));
            // currentPerClass already prepared above

            FlowAllocator.Result flow = (data.lat != null && data.lon != null) ?
                FlowAllocator.allocate(A, currentPerClass, data.lat, data.lon) :
                FlowAllocator.allocate(A, currentPerClass);
            // Quick summary: total borrowed per class
            for (int c = 0; c < C; c++) {
                double total = 0.0;
                for (int from = 0; from < Z; from++)
                    for (int to = 0; to < Z; to++)
                        total += flow.flows[c][from][to];
                System.out.println("Class " + data.classNames[c] + " total borrowed: " + total);
            }

        } catch (Exception e) {
            System.err.println("Thesis runner error: " + e.getMessage());
            e.printStackTrace();
        }
    }

}

// From their example fa config for f11 griewank
        // FireflyAlgorithm fa = new FireflyAlgorithm(
        //         beale,
        //         10,
        //         lowerBound,
        //         upperBound,
        //         1.0,
        //         1.0,
        //         0.2,
        //         0.001,
        //         5000
        // );
