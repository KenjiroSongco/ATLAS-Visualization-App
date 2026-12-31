package atlas.simulation;

import atlas.CyclePlan;
import atlas.CycleState;
import atlas.SignalState;
import atlas.road.Approach;
import atlas.simulation.SignalStatus.Stage;
import java.util.List;
import java.util.Set;

/**
 * Shows one cycle of a plan on the signals of a junction. The plan decides every green and clearance
 * boundary; this class only divides each clearance into yellow and then red for everyone.
 */
public final class SignalProgram {
    /** The first part of a clearance interval. The rest of it is all red. */
    public static final double YELLOW_SECONDS = 3;

    private final CyclePlan plan;
    private final List<Approach> approaches;

    /** @param approaches the approach that each phase of the plan serves, in the same order */
    public SignalProgram(CyclePlan plan, List<Approach> approaches) {
        this.plan = plan;
        this.approaches = List.copyOf(approaches);
        if (approaches.size() != plan.intervals().size() || Set.copyOf(approaches).size() != approaches.size())
            throw new IllegalArgumentException("Each phase needs an approach of its own: " + approaches);
    }

    public CyclePlan plan() {
        return plan;
    }

    public List<Approach> approaches() {
        return approaches;
    }

    /** @throws IllegalArgumentException if the time is negative or not a number */
    public SignalStatus at(double seconds) {
        if (seconds >= plan.cycleSeconds()) return SignalStatus.COMPLETE;
        CycleState state = plan.stateAt(seconds);
        Approach owner = approaches.get(state.phaseIndex());
        double elapsed = state.elapsedSeconds();
        if (state.signal() == SignalState.GREEN)
            return new SignalStatus(Stage.GREEN, state.phase(), owner, elapsed, state.remainingSeconds());
        double yellow = Math.min(YELLOW_SECONDS, state.phase().clearanceEnd() - state.phase().greenEnd());
        if (elapsed < yellow)
            return new SignalStatus(Stage.YELLOW, state.phase(), owner, elapsed, yellow - elapsed);
        return new SignalStatus(Stage.ALL_RED, state.phase(), owner, elapsed - yellow, state.remainingSeconds());
    }
}
