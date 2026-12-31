package atlas.simulation;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.road.IntersectionGeometry;
import java.util.Collections;
import java.util.List;

/** A run whose signals follow the plan exactly, because its cars only enter if they clear in time. */
final class PlannedRun implements CycleRun {
    private final SignalProgram signals;
    private final TrafficSimulation traffic;
    /** Whole nanoseconds, so that equal times are equal however many frames led to them. */
    private final long cycleNanos;
    private long nanos;

    PlannedRun(IntersectionGeometry geometry, SignalProgram signals, long seed) {
        this.signals = signals;
        traffic = new TrafficSimulation(geometry, signals, seed);
        cycleNanos = nanos(signals.plan().cycleSeconds());
    }

    private static long nanos(double seconds) {
        return (long) Math.ceil(seconds * TrafficSimulation.NANOS_PER_SECOND);
    }

    @Override public CyclePlan plan() {
        return signals.plan();
    }

    @Override public long nanos() {
        return nanos;
    }

    @Override public boolean complete() {
        return nanos == cycleNanos;
    }

    @Override public void advanceTo(long target) {
        nanos = Math.min(target, cycleNanos);
        traffic.advanceTo(nanos);
    }

    @Override public void advanceToNextPhase() {
        for (PhaseInterval phase : plan().intervals()) {
            long start = nanos(phase.greenStart());
            if (start > nanos) {
                advanceTo(start);
                return;
            }
        }
        advanceTo(cycleNanos);
    }

    @Override public SignalStatus signal() {
        return complete() ? SignalStatus.COMPLETE : signals.at(planSeconds());
    }

    @Override public List<Vehicle> vehicles() {
        return traffic.vehicles();
    }

    @Override public double planSeconds() {
        return (double) nanos / TrafficSimulation.NANOS_PER_SECOND;
    }

    @Override public List<Double> overruns() {
        return Collections.nCopies(plan().intervals().size(), 0.0);
    }

    @Override public boolean holding() {
        return false;
    }
}
