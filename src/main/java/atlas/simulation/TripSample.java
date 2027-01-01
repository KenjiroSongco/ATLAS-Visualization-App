package atlas.simulation;

import java.util.Collection;
import java.util.OptionalDouble;

/**
 * How travel times and delays are spread over the vehicles that completed their trip most recently. A
 * percentile is the smallest time in the sample that at least that share of the sample does not exceed, so it
 * is always the time of a real vehicle. All are empty while nobody has finished.
 *
 * @param trips how many vehicles the sample has
 * @param wholeRun whether these are all completed vehicles of the run, and not only the latest
 */
public record TripSample(int trips, boolean wholeRun, OptionalDouble travelP50, OptionalDouble travelP95,
        OptionalDouble delayP50, OptionalDouble delayP95) {
    /** The most vehicles in a sample. */
    public static final int MOST_TRIPS = 1000;

    /** @param completed how many vehicles have finished in the whole run */
    static TripSample of(Collection<VehicleTrip> recent, long completed) {
        double[] travel = recent.stream().mapToDouble(VehicleTrip::elapsedSeconds).sorted().toArray();
        double[] delay = recent.stream().mapToDouble(trip -> trip.delaySeconds().orElseThrow()).sorted().toArray();
        return new TripSample(travel.length, travel.length == completed, percentile(50, travel),
                percentile(95, travel), percentile(50, delay), percentile(95, delay));
    }

    /** By nearest rank. */
    static OptionalDouble percentile(int percent, double... sorted) {
        if (sorted.length == 0) return OptionalDouble.empty();
        // In whole numbers, as 0.95 times a count can miss a whole rank by a rounding error.
        int rank = (sorted.length * percent + 99) / 100;
        return OptionalDouble.of(sorted[rank - 1]);
    }
}
