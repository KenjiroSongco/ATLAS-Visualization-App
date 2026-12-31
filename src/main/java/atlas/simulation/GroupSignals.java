package atlas.simulation;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.simulation.SignalStatus.Stage;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Plays a plan of grouped phases, step by step. Decision O-07: the plan's cycle covers the planned greens
 * and clearances only. If the junction is not clear when a clearance should end, all signals stay red
 * until it is. The plan waits meanwhile, so every later green keeps its full length, and the extra time
 * is counted separately as an overrun of that phase.
 */
final class GroupSignals {
    private static final double STEP = ApproachTraffic.STEP;
    /** Sums of greens may miss a round number by a rounding error, which must not cost a step. */
    static final double ROUNDING = 1e-9;

    private final CyclePlan plan;
    private final List<SignalGroup> groups;
    private final long[] heldSteps;
    private long planSteps;
    /** Seconds since the last step. They count for the plan or, during a hold, for the overrun. */
    private double sinceStep;
    private int index;
    private boolean holding;

    /** @param groups what each phase of the plan releases, in the same order */
    GroupSignals(CyclePlan plan, List<SignalGroup> groups) {
        this.plan = plan;
        this.groups = List.copyOf(groups);
        if (groups.size() != plan.intervals().size())
            throw new IllegalArgumentException("Each phase needs a group of its own");
        heldSteps = new long[groups.size()];
    }

    CyclePlan plan() {
        return plan;
    }

    /** The current phase, or the number of phases once the cycle is complete. */
    int index() {
        return index;
    }

    boolean complete() {
        return index == groups.size();
    }

    /** Whether the planned clearance is over but the junction is not clear yet. */
    boolean holding() {
        return holding;
    }

    /** Lets part of the next step pass. No stage begins or ends before the step is over. */
    void passPart(double secondsSinceStep) {
        sinceStep = secondsSinceStep;
    }

    /** Moves on to the end of the next step. */
    void advance(boolean junctionClear) {
        sinceStep = 0;
        if (complete()) return;
        if (holding) heldSteps[index]++;
        else planSteps++;
        boolean over = planSteps * STEP >= plannedEnd() - ROUNDING;
        holding = over && !junctionClear;
        if (over && junctionClear) index++;
    }

    /** When the current phase should end by the plan, or the whole cycle once it is complete. */
    double plannedEnd() {
        return complete() ? plan.cycleSeconds() : plan.intervals().get(index).clearanceEnd();
    }

    /** How far the plan has got. Stands still during a hold. */
    double planSeconds() {
        return Math.min(planSteps * STEP + (holding ? 0 : sinceStep), plan.cycleSeconds());
    }

    List<Double> overruns() {
        return IntStream.range(0, heldSteps.length).mapToObj(this::overrun).toList();
    }

    private double overrun(int phase) {
        return heldSteps[phase] * STEP + (holding && phase == index ? sinceStep : 0);
    }

    SignalStatus status() {
        if (complete()) return SignalStatus.COMPLETE;
        PhaseInterval phase = plan.intervals().get(index);
        double step = planSteps * STEP;
        double now = planSeconds();
        if (step < phase.greenEnd() - ROUNDING)
            return status(Stage.GREEN, phase, now - phase.greenStart(), phase.greenEnd() - now);
        double yellowEnd = Math.min(phase.greenEnd() + SignalProgram.YELLOW_SECONDS, phase.clearanceEnd());
        if (step < yellowEnd - ROUNDING)
            return status(Stage.YELLOW, phase, now - phase.greenEnd(), yellowEnd - now);
        return status(Stage.ALL_RED, phase, now - yellowEnd + overrun(index), phase.clearanceEnd() - now);
    }

    /** Boundaries may fall between two steps, so a stage can seem to start or end a moment early. */
    private SignalStatus status(Stage stage, PhaseInterval phase, double elapsed, double remaining) {
        return new SignalStatus(stage, phase, null, groups.get(index).movements(),
                Math.max(0, elapsed), Math.max(0, remaining));
    }
}
