package atlas.simulation;

import atlas.road.IntersectionGeometry;
import java.util.ArrayList;
import java.util.List;

/**
 * Cars driving straight through a junction under a signal program. Time moves in fixed steps and only
 * when asked, so the traffic at a given time depends on the seed and never on how it was reached.
 */
public final class TrafficSimulation {
    static final int STEPS_PER_SECOND = 64;
    static final long NANOS_PER_SECOND = 1_000_000_000L;

    private final SignalProgram signals;
    private final List<ApproachTraffic> approaches;
    private long nanos;
    private long steps;

    public TrafficSimulation(IntersectionGeometry geometry, SignalProgram signals, long seed) {
        this.signals = signals;
        approaches = TrafficSeeder.seed(geometry, signals, seed);
    }

    /** @throws IllegalArgumentException if that time has already passed */
    public void advanceTo(long nanos) {
        if (nanos < this.nanos)
            throw new IllegalArgumentException("Cannot go back from " + this.nanos + " to " + nanos + " ns");
        this.nanos = nanos;
        long needed = Math.ceilDiv(nanos * STEPS_PER_SECOND, NANOS_PER_SECOND);
        for (; steps < needed; steps++) {
            double now = (double) steps / STEPS_PER_SECOND;
            SignalStatus signal = signals.at(now);
            for (ApproachTraffic approach : approaches) approach.step(now, signal);
        }
    }

    /**
     * The cars on the road now, approach by approach and front to back. Positions between two steps are
     * interpolated, so movement is smooth at any frame rate and playback speed.
     */
    public List<Vehicle> vehicles() {
        double ahead = (double) (steps * NANOS_PER_SECOND - nanos * STEPS_PER_SECOND) / NANOS_PER_SECOND;
        List<Vehicle> vehicles = new ArrayList<>();
        for (ApproachTraffic approach : approaches) approach.addVehicles(vehicles, 1 - ahead);
        return vehicles;
    }
}
