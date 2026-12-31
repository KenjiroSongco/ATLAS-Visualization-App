package atlas.simulation;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.Turn;
import java.util.List;

/**
 * All signals of the junction at one instant.
 *
 * @param phase the phase the stage belongs to, which for ALL_RED is the one that just ended, or null
 *     once the cycle is complete
 * @param owner the approach that phase serves, or null if it serves several or the cycle is complete
 * @param served the movements that phase releases, empty once the cycle is complete
 * @param elapsedSeconds time since this stage began
 * @param remainingSeconds time until the next stage is planned to begin
 */
public record SignalStatus(Stage stage, PhaseInterval phase, Approach owner, List<Movement> served,
        double elapsedSeconds, double remainingSeconds) {
    /** YELLOW and ALL_RED are the two parts of a clearance interval. */
    public enum Stage { GREEN, YELLOW, ALL_RED, COMPLETE }

    /** After the end of the cycle no phase is active and every signal is red. */
    static final SignalStatus COMPLETE = new SignalStatus(Stage.COMPLETE, null, null, 0, 0);

    public SignalStatus {
        served = List.copyOf(served);
    }

    /** For a phase that releases everything from one approach, or nothing if there is no owner. */
    SignalStatus(Stage stage, PhaseInterval phase, Approach owner,
            double elapsedSeconds, double remainingSeconds) {
        this(stage, phase, owner, owner == null ? List.of() : List.of(new Movement(owner, Turn.LEFT),
                new Movement(owner, Turn.STRAIGHT), new Movement(owner, Turn.RIGHT)),
                elapsedSeconds, remainingSeconds);
    }

    /** What an approach shows if any of its movements is served. */
    public SignalAspect aspect(Approach approach) {
        return aspect(served.stream().anyMatch(movement -> movement.approach() == approach));
    }

    /** What the signal for one turn of an approach shows. */
    public SignalAspect aspect(Approach approach, Turn turn) {
        return aspect(served.contains(new Movement(approach, turn)));
    }

    private SignalAspect aspect(boolean isServed) {
        if (!isServed) return SignalAspect.RED;
        return switch (stage) {
            case GREEN -> SignalAspect.GREEN;
            case YELLOW -> SignalAspect.YELLOW;
            case ALL_RED, COMPLETE -> SignalAspect.RED;
        };
    }

    /** How much of the stage has passed, from 0 to 1. */
    public double progress() {
        double total = elapsedSeconds + remainingSeconds;
        return total > 0 ? elapsedSeconds / total : 1;
    }
}
