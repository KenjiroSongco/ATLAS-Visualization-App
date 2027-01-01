package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Turn;
import java.util.OptionalDouble;

/**
 * One vehicle's way through the run, up to some moment or to its end. The time since its arrival is made up
 * of three parts that never overlap: waiting outside, being slow on the road and moving on the road.
 *
 * @param lane inbound, counting from 0 at the centre line
 * @param arrivalSeconds since the start of the run, or 0 for those of the starting queue. Whatever they may
 *     have waited before the run is unknown and not counted.
 * @param admittedSeconds when it got onto the simulated road, or empty if it still waits outside
 * @param exitSeconds when its rear left the simulated road, or empty if it has not finished
 * @param externalWaitSeconds from its arrival until it was admitted, or until now
 * @param slowSeconds on the road at 5 km/h or less, including all of stoppedSeconds
 * @param stoppedSeconds on the road at a speed of exactly 0
 * @param movingSeconds on the road at more than 5 km/h
 * @param stops how often it came to a stand on the road. Standing at the start of the run is not a stop.
 * @param unimpededSeconds how long the same vehicle would take from the same place on the same path, alone
 *     and without signals. Only known once it has finished.
 */
public record VehicleTrip(int id, Approach approach, Turn turn, int lane, VehicleType type,
        double arrivalSeconds, OptionalDouble admittedSeconds, OptionalDouble exitSeconds,
        double externalWaitSeconds, double slowSeconds, double stoppedSeconds, double movingSeconds, int stops,
        OptionalDouble unimpededSeconds) {
    public boolean finished() {
        return exitSeconds.isPresent();
    }

    public boolean waitingOutside() {
        return admittedSeconds.isEmpty();
    }

    /** From its arrival to its exit, or to now if it has not finished. */
    public double elapsedSeconds() {
        return externalWaitSeconds + slowSeconds + movingSeconds;
    }

    /** How much longer the whole trip took than it would have unimpeded. Empty until it has finished. */
    public OptionalDouble delaySeconds() {
        return finished() ? OptionalDouble.of(elapsedSeconds() - unimpededSeconds.getAsDouble())
                : OptionalDouble.empty();
    }
}
