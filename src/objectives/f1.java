// The Goldstein-Price Function (based on the original source code)

package objectives;

import core.ObjectiveFunction;

public class f1 extends ObjectiveFunction {
    @Override
    public double evaluate(double[] x) {
    double first = 0.0;
    double second = 0.0;
    first = (1.0 + (x[0] + x[1] + 1.0) * (x[0] + x[1] + 1.0) * (19.0 - 14.0 * x[0] + 3.0 * x[0] * x[0] - 14.0 * x[1] + 6.0 * x[0] * x[1] + 3.0 * x[1] * x[1]));
    second = 30.0 + (2.0 * x[0] - 3.0 * x[1]) * (2.0 * x[0] - 3.0 * x[1]) * (18.0 - 32.0 * x[0] + 12.0 * x[0] * x[0] + 48.0 * x[1] - 36.0 * x[0] * x[1] + 27 * x[1] * x[1]);
    return first * second;
    }
}
