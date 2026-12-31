package atlas.simulation;

import atlas.PhaseInterval;
import atlas.road.Approach;

/**
 * All signals of the junction at one instant.
 *
 * @param phase the phase the stage belongs to, which for ALL_RED is the one that just ended, or null
 *     once the cycle is complete
 * @param owner the approach that phase serves, or null once the cycle is complete
 * @param elapsedSeconds time since this stage began
 * @param remainingSeconds time until the next stage
 */
public record SignalStatus(Stage stage, PhaseInterval phase, Approach owner,
        double elapsedSeconds, double remainingSeconds) {
    /** YELLOW and ALL_RED are the two parts of a clearance interval. */
    public enum Stage { GREEN, YELLOW, ALL_RED, COMPLETE }

    /** After the end of the cycle no phase is active and every signal is red. */
    static final SignalStatus COMPLETE = new SignalStatus(Stage.COMPLETE, null, null, 0, 0);

    public SignalAspect aspect(Approach approach) {
        if (approach != owner) return SignalAspect.RED;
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
