package atlas.simulation;

import atlas.ScoringConfig;
import java.util.OptionalDouble;

/**
 * How the signals of an evaluation run are controlled.
 *
 * @param alpha the speed sensitivity of D03, and empty for the other methods
 * @param speedLossPercent how many of the speed samples get lost on their way to the controller. Queues are
 *     always known, and what is measured for the evaluation never depends on the sensors.
 */
public record ControlPolicy(Method method, OptionalDouble alpha, int speedLossPercent) {
    public enum Method {
        /** The same green for every phase in every cycle, whatever the traffic is like. */
        FIXED,
        /** A new plan for every cycle by the original formula in {@link atlas.baseline.TrafficLightAlgorithm}. */
        HISTORICAL,
        /** A new plan for every cycle by the experimental D03 model, as in the adaptive mode. */
        D03
    }

    public static final int ALL_LOST = 100;

    /** @throws IllegalArgumentException if a setting is out of its range or does not belong to the method */
    public ControlPolicy {
        if (method == null || alpha == null) throw new IllegalArgumentException("Missing control setting");
        if (alpha.isPresent() != (method == Method.D03))
            throw new IllegalArgumentException(method == Method.D03 ? "D03 needs an alpha"
                    : "Only D03 has an alpha, not " + method);
        if (speedLossPercent < 0 || speedLossPercent > ALL_LOST)
            throw new IllegalArgumentException("The loss of speed samples must be 0 to " + ALL_LOST + " percent: "
                    + speedLossPercent);
        if (method == Method.FIXED && speedLossPercent != 0)
            throw new IllegalArgumentException("FIXED uses no speed samples, so none can be lost");
        if (alpha.isPresent()) alpha = OptionalDouble.of(scoring(alpha.getAsDouble()).alpha());
    }

    public static ControlPolicy fixed() {
        return new ControlPolicy(Method.FIXED, OptionalDouble.empty(), 0);
    }

    public static ControlPolicy historical(int speedLossPercent) {
        return new ControlPolicy(Method.HISTORICAL, OptionalDouble.empty(), speedLossPercent);
    }

    public static ControlPolicy d03(double alpha, int speedLossPercent) {
        return new ControlPolicy(Method.D03, OptionalDouble.of(alpha), speedLossPercent);
    }

    /** With the usual reference speed. */
    static ScoringConfig scoring(double alpha) {
        return new ScoringConfig(ScoringConfig.DEFAULT.referenceSpeed(), alpha);
    }
}
