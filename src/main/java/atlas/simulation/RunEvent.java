package atlas.simulation;

import java.util.List;
import java.util.Optional;

/**
 * Something that lasted for a while during a run. It starts and ends with a whole simulation step.
 *
 * @param cycle the one it belongs to, counting from 0
 * @param phase the label of the phase whose clearance was held, or empty for the other kinds
 * @param startSeconds since the start of the run
 * @param durationSeconds in all, or so far if it is ongoing
 * @param reasons for a fallback, as in {@link AdaptivePlan#fallbackReasons}. Otherwise empty. Unmodifiable.
 */
public record RunEvent(Kind kind, int cycle, Optional<String> phase, double startSeconds,
        double durationSeconds, boolean ongoing, List<String> reasons) {
    public enum Kind {
        /** A cycle, from its first green to the end of its last clearance, including any hold. */
        CYCLE,
        /** An adaptive plan that had to use queues only. It lasts as long as its cycle. */
        FALLBACK,
        /** All signals stayed red after the planned clearance, because the junction was not clear. */
        CLEARANCE_OVERRUN
    }

    public RunEvent {
        reasons = List.copyOf(reasons);
    }

    public double endSeconds() {
        return startSeconds + durationSeconds;
    }

    RunEvent at(double now, boolean stillOngoing) {
        return new RunEvent(kind, cycle, phase, startSeconds, now - startSeconds, stillOngoing, reasons);
    }
}
