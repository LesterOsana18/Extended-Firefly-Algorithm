// The Beale Function (based on the original source code)

package objectives;

import core.ObjectiveFunction;

public class f2 extends ObjectiveFunction {
    @Override
    public double evaluate(double[] x) {
        double first = 0.0;
        first = ((1.5 - x[0] + x[0] * x[1]) * (1.5 - x[0] + x[0] * x[1])) + ((2.25 - x[0] + x[0] * x[1] * x[1]) * (2.25 - x[0] + x[0] * x[1] * x[1])) + ((2.625 - x[0] + x[0] * x[1] * x[1] * x[1]) * (2.625 - x[0] + x[0] * x[1] * x[1] * x[1]));
        return first;
    }
}
