package atlas.simulation;

import atlas.CyclePlan;
import java.util.List;

/**
 * A run in which the signals and the traffic depend on each other: vehicles wait for the signals, and the
 * signals wait for a junction that is not clear. The end is therefore only known once it is reached.
 */
class JunctionRun<T extends JunctionTraffic> implements CycleRun {
    static final long STEP_NANOS = TrafficSimulation.NANOS_PER_SECOND / TrafficSimulation.STEPS_PER_SECOND;
    /** Skipping to the next phase gives up after a hold of this many seconds, as it may never end. */
    static final int MOST_SKIPPED_HOLD = 60;

    private final List<SignalGroup> groups;
    private final T traffic;
    private GroupSignals signals;
    private long nanos;
    /**
     * Taken by the traffic so far. The last one may end a little after the time that has passed. The
     * signals take a step only once it is over, so none changes before the cars are seen to be clear.
     */
    private long steps;

    JunctionRun(CyclePlan plan, List<SignalGroup> groups, T traffic) {
        this.groups = groups;
        this.traffic = traffic;
        startCycle(plan);
    }

    /** Lets the signals begin a plan. The traffic and the time go on as they are. */
    final void startCycle(CyclePlan plan) {
        signals = new GroupSignals(plan, groups);
    }

    /** Called after every whole step of the traffic and the signals. */
    void stepEnded() {}

    /** How many steps the traffic has taken since the start of the run. */
    final long steps() {
        return steps;
    }

    T traffic() {
        return traffic;
    }

    @Override public CyclePlan plan() {
        return signals.plan();
    }

    @Override public long nanos() {
        return nanos;
    }

    @Override public boolean complete() {
        return signals.complete();
    }

    @Override public void advanceTo(long target) {
        while (!signals.complete() && nanos < target) {
            if (nanos == steps * STEP_NANOS) {
                traffic.step(steps * ApproachTraffic.STEP, signals.status());
                steps++;
            }
            long stepEnd = steps * STEP_NANOS;
            nanos = Math.min(target, stepEnd);
            if (nanos == stepEnd) {
                signals.advance(traffic.junctionClear());
                stepEnded();
            } else signals.passPart((double) (nanos - (stepEnd - STEP_NANOS)) / TrafficSimulation.NANOS_PER_SECOND);
        }
    }

    @Override public void advanceToNextPhase() {
        int phase = signals.index();
        int heldSteps = 0;
        while (!signals.complete() && signals.index() == phase
                && heldSteps < MOST_SKIPPED_HOLD * TrafficSimulation.STEPS_PER_SECOND) {
            advanceTo((nanos / STEP_NANOS + 1) * STEP_NANOS);
            if (signals.holding()) heldSteps++;
        }
    }

    @Override public SignalStatus signal() {
        return signals.status();
    }

    /** Positions between two steps are interpolated, so movement is smooth at any frame rate. */
    @Override public List<Vehicle> vehicles() {
        return traffic.vehicles(1 - (double) (steps * STEP_NANOS - nanos) / STEP_NANOS);
    }

    @Override public double planSeconds() {
        return signals.planSeconds();
    }

    @Override public List<Double> overruns() {
        return signals.overruns();
    }

    @Override public boolean holding() {
        return signals.holding();
    }

    @Override public int waitingOutside() {
        return traffic.waitingOutside();
    }
}
