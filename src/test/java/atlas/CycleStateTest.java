package atlas;

import static atlas.SignalState.CLEARANCE;
import static atlas.SignalState.GREEN;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CycleStateTest {
    private static final double TOLERANCE = 1e-6;

    /** The T12 scenario: greens 42.5, 17, 25.5 and 15 s, each followed by 5 s of clearance. */
    private static final CyclePlan T12 =
            plan(TimingConfig.DEFAULT, 25, 10, 15, 8);

    private static CyclePlan plan(TimingConfig timing, double... scores) {
        List<ScoredPhase> phases = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) phases.add(new ScoredPhase("P" + i, scores[i]));
        return CyclePlan.from(phases, timing);
    }

    private static PhaseInterval interval(CyclePlan plan, int index) {
        return plan.intervals().get(index);
    }

    private static void assertState(CyclePlan plan, double time, int index, SignalState signal) {
        CycleState state = plan.stateAt(time);
        assertEquals(index, state.phaseIndex(), () -> "phase at " + time);
        assertEquals(signal, state.signal(), () -> "signal at " + time);
        assertSame(interval(plan, index), state.phase());
    }

    private static void assertNothingGreen(CycleState state, int phaseCount) {
        for (int i = -1; i <= phaseCount; i++) {
            assertFalse(state.isGreen(i), "isGreen(" + i + ")");
        }
    }

    /** Every non-empty interval owns its start and everything up to, but excluding, its end. */
    private static void assertHalfOpenIntervals(CyclePlan plan) {
        for (int i = 0; i < plan.intervals().size(); i++) {
            PhaseInterval p = interval(plan, i);
            if (p.greenEnd() > p.greenStart()) {
                assertState(plan, p.greenStart(), i, GREEN);
                assertEquals(0.0, plan.stateAt(p.greenStart()).elapsedSeconds());
                assertState(plan, Math.nextDown(p.greenEnd()), i, GREEN);
            }
            if (p.clearanceEnd() > p.greenEnd()) {
                assertState(plan, p.greenEnd(), i, CLEARANCE);
                assertEquals(0.0, plan.stateAt(p.greenEnd()).elapsedSeconds());
                assertState(plan, Math.nextDown(p.clearanceEnd()), i, CLEARANCE);
            }
        }
    }

    @Test void startsGreenAtZero() {
        CycleState state = T12.stateAt(0);
        assertState(T12, 0, 0, GREEN);
        assertEquals(0.0, state.elapsedSeconds());
        assertEquals(42.5, state.remainingSeconds(), TOLERANCE);
        assertState(T12, Math.nextUp(0.0), 0, GREEN);
        assertEquals(Double.MIN_VALUE, T12.stateAt(Math.nextUp(0.0)).elapsedSeconds());
    }

    @Test void t12MidpointsOfAllEightIntervals() {
        double[][] greens = {{0, 42.5}, {47.5, 64.5}, {69.5, 95}, {100, 115}};
        for (int i = 0; i < 4; i++) {
            double start = greens[i][0], end = greens[i][1];
            assertMidpoint(start, end, i, GREEN);
            assertMidpoint(end, end + 5, i, CLEARANCE);
        }
    }

    private static void assertMidpoint(double start, double end, int index, SignalState signal) {
        double time = (start + end) / 2;
        assertState(T12, time, index, signal);
        CycleState state = T12.stateAt(time);
        assertEquals((end - start) / 2, state.elapsedSeconds(), TOLERANCE);
        assertEquals((end - start) / 2, state.remainingSeconds(), TOLERANCE);
    }

    @Test void everyGreenEndStartsClearance() {
        for (int i = 0; i < 4; i++) {
            PhaseInterval p = interval(T12, i);
            assertState(T12, Math.nextDown(p.greenEnd()), i, GREEN);
            assertState(T12, p.greenEnd(), i, CLEARANCE);
            assertState(T12, Math.nextUp(p.greenEnd()), i, CLEARANCE);

            CycleState boundary = T12.stateAt(p.greenEnd());
            assertEquals(0.0, boundary.elapsedSeconds());
            assertEquals(5, boundary.remainingSeconds(), TOLERANCE);
            assertNothingGreen(boundary, 4);
        }
    }

    @Test void everyClearanceEndStartsTheNextGreen() {
        for (int i = 0; i < 3; i++) {
            double end = interval(T12, i).clearanceEnd();
            assertState(T12, Math.nextDown(end), i, CLEARANCE);
            assertState(T12, end, i + 1, GREEN);
            assertState(T12, Math.nextUp(end), i + 1, GREEN);
            assertEquals(0.0, T12.stateAt(end).elapsedSeconds());
            assertNothingGreen(T12.stateAt(Math.nextDown(end)), 4);
            assertTrue(T12.stateAt(Math.nextDown(end)).remainingSeconds() > 0);
        }
    }

    @Test void cycleEndIsExclusiveAndNeverWraps() {
        double end = T12.cycleSeconds();
        assertState(T12, Math.nextDown(end), 3, CLEARANCE);
        for (double time : new double[] {end, Math.nextUp(end), end + 1, 2 * end}) {
            assertThrows(IllegalArgumentException.class, () -> T12.stateAt(time), "at " + time);
        }
    }

    @Test void negativeZeroIsZero() {
        CycleState state = T12.stateAt(-0.0);
        assertEquals(T12.stateAt(0.0), state);
        // assertEquals on doubles tells -0.0 and 0.0 apart.
        assertEquals(0.0, state.elapsedSeconds());
    }

    @Test void rejectsNegativeAndNonFiniteTimes() {
        for (double time : new double[] {Math.nextDown(0.0), -1, -120, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> T12.stateAt(time), "at " + time);
        }
    }

    @Test void customClearanceDurations() {
        CyclePlan plan = plan(new TimingConfig(90, 3.5, 10, 70), 3, 2, 1);
        CycleState state = plan.stateAt(41.5);
        assertEquals(0, state.phaseIndex());
        assertEquals(CLEARANCE, state.signal());
        assertEquals(1.75, state.elapsedSeconds(), TOLERANCE);
        assertEquals(1.75, state.remainingSeconds(), TOLERANCE);
        assertState(plan, 44, 1, GREEN);
        assertHalfOpenIntervals(plan);
    }

    @Test void zeroClearanceGoesStraightToTheNextGreen() {
        CyclePlan plan = plan(new TimingConfig(120, 0, 0, 120), 1, 1);
        double change = interval(plan, 0).greenEnd();
        assertState(plan, Math.nextDown(change), 0, GREEN);
        assertState(plan, change, 1, GREEN);
        assertState(plan, Math.nextUp(change), 1, GREEN);
        assertHalfOpenIntervals(plan);
    }

    @Test void emptyIntervalsAreSkipped() {
        // Phases 0 and 2 have neither green nor clearance.
        CyclePlan plan = plan(new TimingConfig(120, 0, 0, 120), 0, 1, 0);
        assertState(plan, 0, 1, GREEN);
        assertState(plan, 60, 1, GREEN);
        assertState(plan, Math.nextDown(plan.cycleSeconds()), 1, GREEN);
    }

    @Test void zeroGreenPhaseStillClears() {
        CyclePlan plan = plan(new TimingConfig(120, 5, 0, 120), 0, 1);
        CycleState state = plan.stateAt(0);
        assertState(plan, 0, 0, CLEARANCE);
        assertEquals(0.0, state.elapsedSeconds());
        assertEquals(5, state.remainingSeconds());
        assertNothingGreen(state, 2);
        assertState(plan, Math.nextDown(5.0), 0, CLEARANCE);
        assertState(plan, 5, 1, GREEN);
        assertHalfOpenIntervals(plan);
    }

    @Test void usesStoredBoundariesWithoutRounding() {
        CyclePlan plan = plan(new TimingConfig(0.3, 0, 0.1, 1), 1, 1, 1);
        // The stored end is one ulp past the decimal 0.3, so 0.3 is still inside the cycle.
        assertEquals(Math.nextUp(0.3), plan.cycleSeconds());
        assertState(plan, 0.3, 2, GREEN);
        assertThrows(IllegalArgumentException.class, () -> plan.stateAt(Math.nextUp(0.3)));
        assertHalfOpenIntervals(plan);
    }

    @Test void everyGeneratedPlanIsQueryable() {
        Random r = new Random(20261230);
        double[] clearances = {0, 0.1, 3.5, 5};
        for (int trial = 0; trial < 2000; trial++) {
            int n = 2 + r.nextInt(5);
            double clearance = clearances[r.nextInt(clearances.length)];
            double min = r.nextInt(3) == 0 ? 0 : r.nextDouble() * 20;
            double max = min + 1 + r.nextDouble() * 60;
            double cycle = n * (clearance + min + r.nextDouble() * (max - min));
            double[] scores = new double[n];
            for (int i = 0; i < n; i++) scores[i] = r.nextInt(4) == 0 ? 0 : r.nextInt(1000);
            assertHalfOpenIntervals(plan(new TimingConfig(cycle, clearance, min, max), scores));
        }
    }

    @Test void onlyTheOwningPhaseIsGreen() {
        CycleState state = T12.stateAt(50); // East green
        assertTrue(state.isGreen(1));
        for (int other : new int[] {-1, 0, 2, 3, 4}) {
            assertFalse(state.isGreen(other), "isGreen(" + other + ")");
        }
        assertNothingGreen(T12.stateAt(66), 4);
    }

    @Test void emptyPlanHasNoState() {
        CyclePlan empty = new CyclePlan(List.of());
        assertThrows(IllegalArgumentException.class, () -> empty.stateAt(0));
    }

    @Test void rejectsPlansThatAreNotContiguous() {
        PhaseInterval first = new PhaseInterval("N", 1, 10, 0, 10, 15);
        // Each plan is queried inside its first 10 s, so the fault need not be at the queried time.
        assertMalformed(new PhaseInterval("N", 1, 10, 5, 15, 20));
        assertMalformed(first, new PhaseInterval("E", 1, 10, 16, 26, 31));      // gap
        assertMalformed(first, new PhaseInterval("E", 1, 10, 14, 24, 29));      // overlap
        assertMalformed(first, new PhaseInterval("E", 1, 10, 15, 14, 29));      // green runs back
        assertMalformed(first, new PhaseInterval("E", 1, 10, 15, 25, 24));      // clearance runs back
        assertMalformed(first, new PhaseInterval("E", 1, 10, 15, Double.NaN, 30));
        assertMalformed(first, new PhaseInterval("E", 1, 10, 15, 25, Double.NaN));
        assertMalformed(first, new PhaseInterval("E", 1, 10, 15, 25, Double.POSITIVE_INFINITY));
    }

    @Test void boundariesAreComparedWithoutTolerance() {
        PhaseInterval first = new PhaseInterval("N", 1, 10, 0, 10, 15);
        CyclePlan exact = new CyclePlan(List.of(first, new PhaseInterval("E", 1, 10, 15.0, 25, 30)));
        assertState(exact, 15.0, 1, GREEN);
        assertMalformed(first, new PhaseInterval("E", 1, 10, Math.nextUp(15.0), 25, 30));
        assertMalformed(first, new PhaseInterval("E", 1, 10, Math.nextDown(15.0), 25, 30));
    }

    private static void assertMalformed(PhaseInterval... intervals) {
        CyclePlan plan = new CyclePlan(List.of(intervals));
        assertThrows(IllegalStateException.class, () -> plan.stateAt(1), plan::toString);
    }

    @Test void stateRejectsInvalidValues() {
        PhaseInterval p = interval(T12, 0);
        assertRejected(-1, p, GREEN, 0, 1);
        assertRejected(0, null, GREEN, 0, 1);
        assertRejected(0, p, null, 0, 1);
        for (double bad : new double[] {-1, -Double.MIN_VALUE, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertRejected(0, p, GREEN, bad, 1);
            assertRejected(0, p, GREEN, 1, bad);
        }
    }

    private static void assertRejected(int index, PhaseInterval phase, SignalState signal,
                                       double elapsed, double remaining) {
        assertThrows(IllegalArgumentException.class,
                () -> new CycleState(index, phase, signal, elapsed, remaining));
    }

    @Test void stateAcceptsZeroAndNormalizesNegativeZero() {
        CycleState state = new CycleState(0, interval(T12, 0), GREEN, -0.0, -0.0);
        assertEquals(0.0, state.elapsedSeconds());
        assertEquals(0.0, state.remainingSeconds());
    }
}
