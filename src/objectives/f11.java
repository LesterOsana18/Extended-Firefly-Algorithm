// The Griewank Function (based on the original source code)

package objectives;

import core.ObjectiveFunction;

public class f11 extends ObjectiveFunction {
    @Override
    public double evaluate(double[] x) {
        double s = 0.0;
        double fact = 1.0;
        int m = x.length;

        for (int i = 0; i < m; i++) {
            s += x[i] * x[i];
        }

        for (int i = 0; i < m; i++) {
            fact *= Math.cos(x[i] / Math.sqrt(i + 1));
        }

        return (s / 4000.0) + 1.0 + (-fact);
    }
}
