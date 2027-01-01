package atlas.simulation;

import atlas.road.Approach;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * What the traffic of an applied road has really done since the start of the run, over all cycles. It is
 * measured from the simulated vehicles themselves, and neither scores nor signals depend on it.
 *
 * <p>The simulation moves in whole steps. Between two of them this tells how things were at the end of the
 * last one, so it never knows more than what is shown. An arrival counts from the step that takes it over,
 * which begins less than one step after it, but its times are counted from the arrival itself.
 *
 * @param nanos the simulated time that all of this is about, at most one step before that of the playback
 * @param approaches by where the vehicles come from. Unmodifiable.
 * @param sample how the times of the latest completed trips are spread
 */
public record TrafficAnalytics(long nanos, TrafficTotals all, Map<Approach, TrafficTotals> approaches,
        TripSample sample) {
    private static final double SECONDS_PER_HOUR = 3600;

    public TrafficAnalytics {
        approaches = Collections.unmodifiableMap(new EnumMap<>(approaches));
    }

    public double seconds() {
        return (double) nanos / TrafficSimulation.NANOS_PER_SECOND;
    }

    /** Vehicles that left the simulated road, by the time since the start of the run. Empty at the start. */
    public OptionalDouble throughputPerHour() {
        return nanos == 0 ? OptionalDouble.empty()
                : OptionalDouble.of(all.completed() * SECONDS_PER_HOUR / seconds());
    }
}
