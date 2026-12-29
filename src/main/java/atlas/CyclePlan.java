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
}
