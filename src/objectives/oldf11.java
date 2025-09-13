// The Griewank Function (based on the original source code that uses the original abstract class)

package objectives;

import core.f_xj;

public class oldf11 extends f_xj {
    @Override
    public double func(double[] x) {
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
