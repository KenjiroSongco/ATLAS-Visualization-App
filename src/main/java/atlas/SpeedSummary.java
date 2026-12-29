package atlas;

import java.util.List;
import java.util.OptionalDouble;

/**
 * Pooled vehicle speed for one phase over one observation window, with its coverage. A sample
 * that arrived with no vehicles is valid and empty; an expected sample that never arrived is a
 * dropout. No coverage level is claimed to be sufficient (D03).
 */
public record SpeedSummary(OptionalDouble speed, int expectedSamples, int validSamples,
                           int emptySamples, long vehicleObservations) {
    public SpeedSummary {
        if (speed == null || expectedSamples < 1 || validSamples < 0
                || validSamples > expectedSamples || emptySamples < 0
                || emptySamples > validSamples)
            throw new IllegalArgumentException("Inconsistent sample counts");
        int occupied = validSamples - emptySamples;
        if (vehicleObservations < occupied || (occupied == 0 && vehicleObservations != 0)
                || speed.isPresent() != (vehicleObservations > 0))
            throw new IllegalArgumentException("Vehicle observations do not match the samples");
        if (speed.isPresent() && !isValid(speed.getAsDouble()))
            throw new IllegalArgumentException("Invalid speed");
    }

    public int dropouts() {
        return expectedSamples - validSamples;
    }

    /**
     * Pools every vehicle speed (km/h, stationary vehicles included) from the samples that
     * arrived. Each inner list is one sample; dropouts are simply absent.
     */
    public static SpeedSummary from(int expectedSamples, List<List<Double>> received) {
        if (received == null) throw new IllegalArgumentException("Missing samples");
        double mean = 0;
        long vehicles = 0;
        int empty = 0;
        for (List<Double> sample : received) {
            if (sample == null) throw new IllegalArgumentException("Missing sample");
            if (sample.isEmpty()) empty++;
            for (Double value : sample) {
                if (value == null || !isValid(value))
                    throw new IllegalArgumentException("Invalid speed measurement: " + value);
                // A running mean, so huge finite speeds cannot overflow a sum.
                mean += (value - mean) / ++vehicles;
            }
        }
        return new SpeedSummary(
                vehicles == 0 ? OptionalDouble.empty() : OptionalDouble.of(mean + 0.0),
                expectedSamples, received.size(), empty, vehicles);
    }

    /** One sample per second of the previous complete cycle. */
    public static int expectedSamples(double previousCycleSeconds) {
        // D03 leaves sampling of fractional cycles open, so no rounding rule is invented here.
        if (previousCycleSeconds < 1 || previousCycleSeconds > Integer.MAX_VALUE
                || previousCycleSeconds != Math.rint(previousCycleSeconds))
            throw new IllegalArgumentException(
                    "Previous cycle must be a whole number of seconds, got "
                            + previousCycleSeconds);
        return (int) previousCycleSeconds;
    }

    private static boolean isValid(double speed) {
        return Double.isFinite(speed) && speed >= 0;
    }
}
