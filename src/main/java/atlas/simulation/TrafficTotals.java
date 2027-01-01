package atlas.simulation;

import java.util.OptionalDouble;

/**
 * What has happened since the start of the run, on one approach or on all. Always
 * {@code generated == waitingOutside + onRoad + completed}. Times are added up over all vehicles, also those
 * that have not finished, up to now. They are explained in {@link VehicleTrip}.
 *
 * @param generated vehicles that have arrived, including the starting queue
 * @param waitingOutside vehicles that have arrived but found no room on the road yet
 * @param onRoad vehicles on the simulated road, before, in or behind the junction
 * @param completed vehicles that have left the simulated road
 * @param slowNow how many of those on the road go at 5 km/h or less now
 * @param stoppedNow how many of them stand still now
 * @param completedTravelSeconds from arrival to exit, of the completed vehicles only
 * @param completedDelaySeconds beyond the unimpeded time, of the completed vehicles only
 */
public record TrafficTotals(long generated, int waitingOutside, int onRoad, long completed, int slowNow,
        int stoppedNow, double externalWaitSeconds, double slowSeconds, double stoppedSeconds,
        double movingSeconds, long stops, double completedTravelSeconds, double completedDelaySeconds) {
    public long unfinished() {
        return (long) waitingOutside + onRoad;
    }

    /** Everyone who is held up now: outside, or on the road at 5 km/h or less. */
    public int queuedNow() {
        return waitingOutside + slowNow;
    }

    /** Per generated vehicle. Those still outside count with their wait so far. */
    public OptionalDouble meanExternalWaitSeconds() {
        return mean(externalWaitSeconds, generated);
    }

    /** Per completed vehicle, over the whole run. */
    public OptionalDouble meanTravelSeconds() {
        return mean(completedTravelSeconds, completed);
    }

    /** Per completed vehicle, over the whole run. */
    public OptionalDouble meanDelaySeconds() {
        return mean(completedDelaySeconds, completed);
    }

    private static OptionalDouble mean(double sum, long count) {
        return count == 0 ? OptionalDouble.empty() : OptionalDouble.of(sum / count);
    }

    TrafficTotals plus(TrafficTotals other) {
        return new TrafficTotals(generated + other.generated, waitingOutside + other.waitingOutside,
                onRoad + other.onRoad, completed + other.completed, slowNow + other.slowNow,
                stoppedNow + other.stoppedNow, externalWaitSeconds + other.externalWaitSeconds,
                slowSeconds + other.slowSeconds, stoppedSeconds + other.stoppedSeconds,
                movingSeconds + other.movingSeconds, stops + other.stops,
                completedTravelSeconds + other.completedTravelSeconds,
                completedDelaySeconds + other.completedDelaySeconds);
    }
}
