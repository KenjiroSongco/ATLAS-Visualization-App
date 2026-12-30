package atlas;

import java.util.ArrayList;
import java.util.List;

/** Immutable simulation result, in input order, for any presentation layer. */
public record CyclePlan(List<PhaseInterval> intervals) {
    public CyclePlan {
        intervals = List.copyOf(intervals);
    }

    public static CyclePlan from(List<ScoredPhase> phases, TimingConfig timing) {
        double[] green = Allocator.allocate(phases, timing);
        List<PhaseInterval> intervals = new ArrayList<>(green.length);
        double start = 0;
        for (int i = 0; i < green.length; i++) {
            ScoredPhase phase = phases.get(i);
            double greenEnd = start + green[i];
            double clearanceEnd = greenEnd + timing.clearance();
            intervals.add(new PhaseInterval(phase.label(), phase.score(), green[i],
                    start, greenEnd, clearanceEnd));
            start = clearanceEnd;
        }
        return new CyclePlan(intervals);
    }

    public double totalGreenSeconds() {
        return intervals.stream().mapToDouble(PhaseInterval::greenSeconds).sum();
    }

    public double totalClearanceSeconds() {
        return intervals.stream().mapToDouble(i -> i.clearanceEnd() - i.greenEnd()).sum();
    }

    public double cycleSeconds() {
        return intervals.isEmpty() ? 0 : intervals.getLast().clearanceEnd();
    }

    /**
     * The signal at a time from the start of this one cycle, using half-open intervals: green is
     * [greenStart, greenEnd) and clearance is [greenEnd, clearanceEnd). Stored boundaries are
     * compared exactly. The time must be from 0 up to, but excluding, cycleSeconds(); repeating
     * cycles is the caller's decision.
     *
     * @throws IllegalArgumentException if the time is outside this cycle or not a number
     * @throws IllegalStateException if the intervals do not follow on from one another
     */
    public CycleState stateAt(double seconds) {
        requireContiguous();
        // Written as a negation so that NaN is rejected too.
        if (!(seconds >= 0 && seconds < cycleSeconds()))
            throw new IllegalArgumentException("Time must be at least 0 and less than "
                    + cycleSeconds() + " s, got " + seconds);
        for (int i = 0; i < intervals.size(); i++) {
            PhaseInterval interval = intervals.get(i);
            // An empty interval ends where it starts, so no time can fall inside it.
            if (seconds < interval.greenEnd())
                return new CycleState(i, interval, SignalState.GREEN,
                        seconds - interval.greenStart(), interval.greenEnd() - seconds);
            if (seconds < interval.clearanceEnd())
                return new CycleState(i, interval, SignalState.CLEARANCE,
                        seconds - interval.greenEnd(), interval.clearanceEnd() - seconds);
        }
        throw new IllegalStateException("No interval at " + seconds);
    }

    /** The public constructor takes any intervals, so a hand-built plan may have gaps. */
    private void requireContiguous() {
        double previousEnd = 0;
        for (PhaseInterval i : intervals) {
            if (i.greenStart() != previousEnd || !(i.greenEnd() >= i.greenStart())
                    || !(i.clearanceEnd() >= i.greenEnd()) || !Double.isFinite(i.clearanceEnd()))
                throw new IllegalStateException("Intervals are not contiguous at " + i.label());
            previousEnd = i.clearanceEnd();
        }
    }
}
