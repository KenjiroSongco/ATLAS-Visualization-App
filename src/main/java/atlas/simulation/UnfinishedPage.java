package atlas.simulation;

import java.util.List;

/**
 * Some of the vehicles that have arrived but not left the simulated road, including those who wait outside.
 *
 * @param nanos the simulated time that this is about, the same as in {@link TrafficAnalytics}
 * @param total how many there are on all pages
 * @param offset how many come before this page
 * @param trips in the order in which the simulation took them over, the starting queue first. Unmodifiable.
 */
public record UnfinishedPage(long nanos, int total, int offset, List<VehicleTrip> trips) {
    /** The most vehicles on one page. */
    public static final int MOST_TRIPS = 200;

    public UnfinishedPage {
        trips = List.copyOf(trips);
    }
}
