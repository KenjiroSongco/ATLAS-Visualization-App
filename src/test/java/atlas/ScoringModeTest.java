package atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class ScoringModeTest {
    private static final ScoringConfig DEFAULT = ScoringConfig.DEFAULT;
    private static final ScoringConfig ALPHA_ZERO = new ScoringConfig(40, 0);

    private static final List<TrafficObservation> COMPLETE = List.of(
            observed("North", 20, 20), observed("East", 10, 40),
            observed("South", 10, 0), observed("West", 8, 40));

    private static final List<TrafficObservation> NORTH_SPEED_MISSING = List.of(
            unobserved("North", 20), observed("East", 10, 40),
            observed("South", 10, 0), observed("West", 8, 40));

    private static TrafficObservation observed(String label, int queue, double speed) {
        return new TrafficObservation(label, queue, OptionalDouble.of(speed));
    }

    private static TrafficObservation unobserved(String label, int queue) {
        return new TrafficObservation(label, queue, OptionalDouble.empty());
    }

    private static ScoringMode mode(List<TrafficObservation> observations, ScoringConfig config,
                                    boolean hasPreviousCycle) {
        return SpeedDeficitScorer.score(observations, config, hasPreviousCycle).mode();
    }

    @Test void completeReadingsUseTheSpeedDeficitModel() {
        assertEquals(ScoringMode.SPEED_DEFICIT, mode(COMPLETE, DEFAULT, true));
    }

    @Test void alphaZeroIsConfiguredQueueOnly() {
        assertEquals(ScoringMode.CONFIGURED_QUEUE_ONLY, mode(COMPLETE, ALPHA_ZERO, true));
    }

    @Test void missingSpeedIsAFallback() {
        assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK, mode(NORTH_SPEED_MISSING, DEFAULT, true));
    }

    @Test void fallbackTakesPrecedenceOverAlphaZero() {
        assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK,
                mode(NORTH_SPEED_MISSING, ALPHA_ZERO, true));
    }

    @Test void noPreviousCycleIsAFallbackAtAnyAlpha() {
        assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK, mode(COMPLETE, DEFAULT, false));
        assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK, mode(COMPLETE, ALPHA_ZERO, false));
    }

    @Test void emptyQueueWithoutASpeedDoesNotFallBack() {
        List<TrafficObservation> emptyRoad = List.of(unobserved("North", 0));
        assertEquals(ScoringMode.SPEED_DEFICIT, mode(emptyRoad, DEFAULT, true));
        assertEquals(ScoringMode.CONFIGURED_QUEUE_ONLY, mode(emptyRoad, ALPHA_ZERO, true));
    }

    @Test void resultRejectsNullOrInconsistentModes() {
        List<ScoredPhase> phases = List.of(new ScoredPhase("North", 1));
        List<String> none = List.of();
        List<String> reasons = List.of("reason");
        assertRejected(phases, null, none);
        assertRejected(phases, null, reasons);
        assertRejected(phases, ScoringMode.QUEUE_ONLY_FALLBACK, none);
        assertRejected(phases, ScoringMode.SPEED_DEFICIT, reasons);
        assertRejected(phases, ScoringMode.CONFIGURED_QUEUE_ONLY, reasons);
    }

    private static void assertRejected(List<ScoredPhase> phases, ScoringMode mode,
                                       List<String> reasons) {
        assertThrows(IllegalArgumentException.class,
                () -> new SpeedDeficitScorer.Result(phases, mode, reasons));
    }
}
