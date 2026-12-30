package atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SpeedDeficitScorerTest {
    private static final ScoringConfig DEFAULT = ScoringConfig.DEFAULT;
    private static final double[][] T12 = {{20, 20}, {10, 40}, {10, 0}, {8, 40}};
    private static final double MISSING = -1; // test-only marker for "no speed"

    private static TrafficObservation observation(String label, int queue, double speed) {
        return new TrafficObservation(label, queue,
                speed == MISSING ? OptionalDouble.empty() : OptionalDouble.of(speed));
    }

    /** Rows are (queue, speed). */
    private static List<TrafficObservation> observations(double[]... rows) {
        List<TrafficObservation> result = new ArrayList<>();
        for (int i = 0; i < rows.length; i++)
            result.add(observation("P" + i, (int) rows[i][0], rows[i][1]));
        return result;
    }

    private static double[] row(double queue, double speed) {
        return new double[] {queue, speed};
    }

    private static SpeedDeficitScorer.Result score(ScoringConfig config, double[]... rows) {
        return SpeedDeficitScorer.score(observations(rows), config, true);
    }

    private static void assertScore(double expected, double actual) {
        double tolerance = Math.max(1e-12, 1e-12 * Math.max(Math.abs(expected), Math.abs(actual)));
        assertEquals(expected, actual, tolerance);
    }

    private static void assertScores(SpeedDeficitScorer.Result result, double... expected) {
        assertEquals(expected.length, result.phases().size());
        for (int i = 0; i < expected.length; i++)
            assertScore(expected[i], result.phases().get(i).score());
    }

    private static void assertGreens(SpeedDeficitScorer.Result result, double... expected) {
        CyclePlan plan = CyclePlan.from(result.phases(), TimingConfig.DEFAULT);
        assertEquals(expected.length, plan.intervals().size());
        for (int i = 0; i < expected.length; i++)
            assertEquals(expected[i], plan.intervals().get(i).greenSeconds(), 1e-6);
        assertEquals(120, plan.cycleSeconds(), 1e-6);
    }

    @Test void t12DefaultScoring() {
        var result = score(DEFAULT, T12);
        assertFalse(result.fallbackApplied());
        assertScores(result, 25, 10, 15, 8);
        assertGreens(result, 42.5, 17, 25.5, 15);
    }

    @Test void t13SinglePhases() {
        assertScores(score(DEFAULT, row(10, 60)), 10);
        assertScores(score(DEFAULT, row(10, 0)), 15); // also T20
        assertScores(score(DEFAULT, row(0, MISSING)), 0);
    }

    @Test void t19AllQueuesEmpty() {
        var result = score(DEFAULT, row(0, 0), row(0, 20), row(0, 40), row(0, MISSING));
        assertFalse(result.fallbackApplied());
        assertScores(result, 0, 0, 0, 0);
        assertGreens(result, 25, 25, 25, 25);
    }

    @Test void t19bOneEmptyQueue() {
        var result = score(DEFAULT, row(0, 0), row(10, 0), row(10, 20), row(10, 40));
        assertScores(result, 0, 15, 12.5, 10);
        assertGreens(result, 15, 34, 28.333333, 22.666667);
    }

    @Test void t21ReferenceSpeed() {
        assertScores(score(DEFAULT, row(10, 40)), 10);
        assertScores(score(new ScoringConfig(60, 0.5), row(10, 30)), 12.5);
    }

    @Test void t22AboveReferenceSpeedIsCapped() {
        assertScores(score(DEFAULT, row(10, 60), row(10, 1e308)), 10, 10);
    }

    @Test void t23EqualSpeeds() {
        var result = score(DEFAULT, row(20, 20), row(10, 20), row(10, 20), row(8, 20));
        assertScores(result, 25, 12.5, 12.5, 10);
        assertGreens(result, 41.666667, 20.833333, 20.833333, 16.666667);
    }

    @Test void t24EqualQueues() {
        var result = score(DEFAULT, row(10, 0), row(10, 20), row(10, 40), row(10, 60));
        assertScores(result, 15, 12.5, 10, 10);
        assertGreens(result, 31.578947, 26.315789, 21.052632, 21.052632);
    }

    @Test void t25AlphaZeroIsQueueOnly() {
        var result = score(new ScoringConfig(40, 0), T12);
        assertFalse(result.fallbackApplied());
        assertScores(result, 20, 10, 10, 8);
        assertGreens(result, 41.666667, 20.833333, 20.833333, 16.666667);
    }

    @Test void t26AlphaOne() {
        var result = score(new ScoringConfig(40, 1), T12);
        assertScores(result, 30, 10, 20, 8);
        assertGreens(result, 42, 15, 28, 15);
    }

    @Test void comparisonBaselinesAtOtherAlphas() {
        var low = score(new ScoringConfig(40, 0.25), T12);
        assertScores(low, 22.5, 10, 12.5, 8);
        assertGreens(low, 42.452830, 18.867925, 23.584906, 15.094340);
        var high = score(new ScoringConfig(40, 0.75), T12);
        assertScores(high, 27.5, 10, 17.5, 8);
        assertGreens(high, 42.5, 15.454545, 27.045455, 15);
    }

    @Test void t28MissingSpeedMakesEveryPhaseQueueOnly() {
        var result = score(DEFAULT, row(20, MISSING), row(10, 40), row(10, 0), row(8, 40));
        assertTrue(result.fallbackApplied());
        assertEquals(List.of("missing speed for P0 (queue 20)"), result.fallbackReasons());
        assertScores(result, 20, 10, 10, 8);
        assertGreens(result, 41.666667, 20.833333, 20.833333, 16.666667);
    }

    @Test void t28FirstCycleIsQueueOnly() {
        var result = SpeedDeficitScorer.score(observations(T12), DEFAULT, false);
        assertEquals(List.of("no previous complete cycle"), result.fallbackReasons());
        assertScores(result, 20, 10, 10, 8);
        assertGreens(result, 41.666667, 20.833333, 20.833333, 16.666667);
    }

    @Test void t28bEmptyQueueMayLackASpeed() {
        var result = score(DEFAULT, row(0, MISSING), row(10, 0));
        assertFalse(result.fallbackApplied());
        assertScores(result, 0, 15);
    }

    @Test void everyMissingSpeedIsReported() {
        var result = score(DEFAULT, row(3, MISSING), row(4, 10), row(5, MISSING));
        assertEquals(List.of("missing speed for P0 (queue 3)", "missing speed for P2 (queue 5)"),
                result.fallbackReasons());
    }

    @Test void invalidSpeedIsRejectedAtConstruction() {
        for (double bad : new double[] {-2, Double.NaN, Double.POSITIVE_INFINITY}) {
            var error = assertThrows(IllegalArgumentException.class,
                    () -> new TrafficObservation("East", 5, OptionalDouble.of(bad)));
            assertTrue(error.getMessage().contains("East"), error.getMessage());
        }
    }

    @Test void scorerRejectsNullInputsWithOrWithoutHistory() {
        List<TrafficObservation> list = new ArrayList<>(observations(row(5, MISSING)));
        list.add(null);
        for (boolean history : new boolean[] {true, false})
            assertThrows(IllegalArgumentException.class,
                    () -> SpeedDeficitScorer.score(list, DEFAULT, history));
        assertThrows(IllegalArgumentException.class,
                () -> SpeedDeficitScorer.score(null, DEFAULT, true));
        assertThrows(IllegalArgumentException.class,
                () -> SpeedDeficitScorer.score(List.of(), null, true));
    }

    @Test void observationValidationAndNormalization() {
        assertThrows(IllegalArgumentException.class, () -> observation("N", -1, 0));
        assertThrows(IllegalArgumentException.class, () -> observation(" ", 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new TrafficObservation("N", 1, null));
        assertEquals("0.0",
                Double.toString(observation("N", 1, -0.0).speed().getAsDouble()));
    }

    @Test void observationLabelIsStripped() {
        assertEquals("North Road", observation("  North Road\t", 1, 0).label());
        assertThrows(IllegalArgumentException.class, () -> observation(null, 1, 0));
    }

    @Test void missingSpeedDoesNotBypassOtherValidation() {
        assertThrows(IllegalArgumentException.class, () -> observation("N", -1, MISSING));
        assertThrows(IllegalArgumentException.class, () -> observation(" ", 1, MISSING));
        assertThrows(IllegalArgumentException.class, () -> observation(null, 0, MISSING));
    }

    @Test void resultIsImmutable() {
        List<ScoredPhase> phases = new ArrayList<>(List.of(new ScoredPhase("N", 1)));
        List<String> reasons = new ArrayList<>(List.of("reason"));
        var result = new SpeedDeficitScorer.Result(phases,
                ScoringMode.QUEUE_ONLY_FALLBACK, reasons);
        phases.clear();
        reasons.clear();
        assertEquals(1, result.phases().size());
        assertEquals(1, result.fallbackReasons().size());
        assertThrows(UnsupportedOperationException.class, () -> result.phases().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.fallbackReasons().clear());
    }

    @Test void t30ScoresAreMonotonic() {
        Random r = new Random(20261229);
        for (int trial = 0; trial < 5000; trial++) {
            int q = r.nextInt(1000);
            double v = r.nextDouble() * 80, alpha = r.nextDouble() * 0.9;
            var config = new ScoringConfig(40, alpha);
            double base = score(config, row(q, v)).phases().get(0).score();
            assertTrue(score(config, row(q + 1, v)).phases().get(0).score() >= base);
            assertTrue(score(new ScoringConfig(40, alpha + 0.1), row(q, v))
                    .phases().get(0).score() >= base);
            assertTrue(score(config, row(q, v + 1)).phases().get(0).score() <= base);
        }
    }

    @Test void t30RaisingOnePhaseScoreRaisesItsGreen() {
        assertGreens(score(DEFAULT, row(20, 20), row(10, 20), row(10, 0), row(8, 40)),
                40.476190, 20.238095, 24.285714, 15);
        CyclePlan moreQueue = CyclePlan.from(
                score(DEFAULT, row(20, 20), row(12, 40), row(10, 0), row(8, 40)).phases(),
                TimingConfig.DEFAULT);
        assertEquals(19.615385, moreQueue.intervals().get(1).greenSeconds(), 1e-6);
    }

    @Test void t32EndToEndWithCaps() {
        var result = score(DEFAULT, row(97, 0), row(1, 0), row(1, 0), row(1, 0));
        assertScores(result, 145.5, 1.5, 1.5, 1.5);
        assertGreens(result, 55, 15, 15, 15);
    }

    @Test void t33LargestQueueDoesNotOverflow() {
        assertScores(score(new ScoringConfig(40, 1), row(Integer.MAX_VALUE, 0)), 4294967294.0);
    }
}
