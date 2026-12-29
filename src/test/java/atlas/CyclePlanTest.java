package atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CyclePlanTest {
    private static final double TOLERANCE = 1e-6;

    private static List<ScoredPhase> phases(double... scores) {
        List<ScoredPhase> phases = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) phases.add(new ScoredPhase("P" + i, scores[i]));
        return phases;
    }

    private static void assertContinuous(CyclePlan plan, TimingConfig timing) {
        double previousEnd = 0;
        for (PhaseInterval i : plan.intervals()) {
            assertEquals(previousEnd, i.greenStart(), "gap or overlap before " + i.label());
            assertEquals(i.greenStart() + i.greenSeconds(), i.greenEnd());
            assertEquals(i.greenEnd() + timing.clearance(), i.clearanceEnd());
            previousEnd = i.clearanceEnd();
        }
        assertEquals(timing.cycle(), previousEnd, TOLERANCE);
        assertEquals(timing.cycle(), plan.cycleSeconds(), TOLERANCE);
    }

    @Test void keepsInputOrderAndUnroundedAllocation() {
        List<ScoredPhase> input = phases(28, 10, 18, 8);
        double[] expected = Allocator.allocate(input, TimingConfig.DEFAULT);
        CyclePlan plan = CyclePlan.from(input, TimingConfig.DEFAULT);
        assertEquals(4, plan.intervals().size());
        for (int i = 0; i < 4; i++) {
            PhaseInterval interval = plan.intervals().get(i);
            assertEquals("P" + i, interval.label());
            assertEquals(input.get(i).score(), interval.score());
            assertEquals(expected[i], interval.greenSeconds());
        }
    }

    @Test void timelineIsContinuousAndEndsAtTheCycle() {
        CyclePlan plan = CyclePlan.from(phases(28, 10, 18, 8), TimingConfig.DEFAULT);
        assertEquals(0, plan.intervals().get(0).greenStart());
        assertContinuous(plan, TimingConfig.DEFAULT);
        assertEquals(100, plan.totalGreenSeconds(), TOLERANCE);
        assertEquals(20, plan.totalClearanceSeconds(), TOLERANCE);
    }

    @Test void usesCustomClearance() {
        var timing = new TimingConfig(90, 3.5, 10, 70);
        CyclePlan plan = CyclePlan.from(phases(3, 2, 1), timing);
        assertContinuous(plan, timing);
        assertEquals(10.5, plan.totalClearanceSeconds(), TOLERANCE);
        assertEquals(79.5, plan.totalGreenSeconds(), TOLERANCE);
    }

    @Test void allowsZeroDurationIntervals() {
        var timing = new TimingConfig(120, 0, 0, 120);
        CyclePlan plan = CyclePlan.from(phases(0, 1, 0), timing);
        assertContinuous(plan, timing);
        assertEquals(0, plan.intervals().get(0).greenSeconds());
        assertEquals(0, plan.intervals().get(0).clearanceEnd());
        assertEquals(120, plan.intervals().get(1).greenSeconds());
        assertEquals(0, plan.intervals().get(2).greenSeconds());
        assertEquals(0, plan.totalClearanceSeconds());
    }

    @Test void copiesAndProtectsIntervals() {
        List<PhaseInterval> source = new ArrayList<>();
        source.add(new PhaseInterval("N", 1, 10, 0, 10, 15));
        CyclePlan plan = new CyclePlan(source);
        source.clear();
        assertEquals(1, plan.intervals().size());
        assertThrows(UnsupportedOperationException.class, () -> plan.intervals().clear());
    }

    @Test void rejectsInfeasibleInput() {
        assertThrows(IllegalArgumentException.class,
                () -> CyclePlan.from(phases(1), TimingConfig.DEFAULT));
        assertThrows(IllegalArgumentException.class,
                () -> CyclePlan.from(null, TimingConfig.DEFAULT));
    }
}
