package atlas.simulation;

import atlas.CyclePlan;
import java.util.List;
import java.util.Optional;

/**
 * One run of signals and traffic through a single cycle, or through one after the other. The plan, the
 * signal and the overruns are those of the current cycle. Time only moves forward.
 */
interface CycleRun {
    CyclePlan plan();

    /** The time that has really passed since the start. */
    long nanos();

    boolean complete();

    /** Moves on to a time, or to the end of the cycle if that comes first. */
    void advanceTo(long nanos);

    /**
     * Moves on to the start of the next green, or to the end of the cycle after the last one. Stops
     * earlier, with all signals still red, if a clearance is held for so long that it may never end.
     */
    void advanceToNextPhase();

    SignalStatus signal();

    List<Vehicle> vehicles();

    /** How far the plan has got, which is less than the time that has passed once there is an overrun. */
    double planSeconds();

    /** How much longer than planned each phase's clearance has lasted so far, in seconds. */
    List<Double> overruns();

    /** Whether a clearance is being held beyond its planned end. */
    boolean holding();

    /** How many vehicles have arrived but found no room on the simulated road yet. */
    default int waitingOutside() {
        return 0;
    }

    /** The current cycle, counting from 0. */
    default int cycleIndex() {
        return 0;
    }

    /** The time that has really passed since the current cycle began. */
    default long cycleNanos() {
        return nanos();
    }

    /** The cycle before the current one, if there was one. */
    default Optional<CompletedCycle> previousCycle() {
        return Optional.empty();
    }

    /** What the current plan is based on, if it was made from measurements. */
    default Optional<AdaptivePlan> adaptivePlan() {
        return Optional.empty();
    }

    /** What has been measured in the current cycle so far. Empty if nothing is measured. */
    default List<LaneCoverage> coverage() {
        return List.of();
    }
}
