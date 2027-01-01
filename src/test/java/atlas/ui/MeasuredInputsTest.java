package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import atlas.CyclePlan;
import atlas.ScoringMode;
import atlas.SpeedSummary;
import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.Turn;
import atlas.simulation.AdaptivePlan;
import atlas.simulation.CompletedCycle;
import atlas.simulation.PhaseLane;
import atlas.simulation.SignalGroup;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/** The words for what an adaptive plan is based on. JavaFX is never started. */
class MeasuredInputsTest {
    private static final PhaseLane LANE = new PhaseLane(new SignalGroup("NS thru", "Straight",
            List.of(new Movement(Approach.NORTH, Turn.STRAIGHT))), Approach.NORTH, 0);

    private static AdaptivePlan.Lane lane(SpeedSummary speed) {
        return new AdaptivePlan.Lane(LANE, 8, 4, Optional.ofNullable(speed), 14.525);
    }

    private static AdaptivePlan plan(ScoringMode mode, List<String> reasons, SpeedSummary speed) {
        return new AdaptivePlan(new CyclePlan(List.of()), mode, reasons, List.of(lane(speed)));
    }

    @Test void theQueueTellsTheRoadFromTheBacklogOutside() {
        assertEquals("Queue 12: 8 on road + 4 outside", MeasuredInputs.lines(lane(null)).getFirst());
    }

    @Test void theSpeedComesWithItsUnitAndCoverage() {
        var speed = new SpeedSummary(OptionalDouble.of(12.34), 126, 120, 30, 542);
        List<String> lines = MeasuredInputs.lines(lane(speed));
        assertEquals("Average 12.3 km/h from 542 vehicle readings", lines.get(2));
        assertEquals("Samples: 120 of 126 received, 30 empty, 6 lost", lines.get(3));
    }

    @Test void nothingIsMadeUpWhereNothingWasMeasured() {
        List<String> first = MeasuredInputs.lines(lane(null));
        assertEquals(List.of("No earlier speed", "No earlier samples"), first.subList(2, 4));
        var empty = new SpeedSummary(OptionalDouble.empty(), 120, 120, 120, 0);
        List<String> lines = MeasuredInputs.lines(lane(empty));
        assertEquals("No speed: 0 vehicle readings", lines.get(2));
        assertEquals("Samples: 120 of 120 received, 120 empty, 0 lost", lines.get(3));
        assertEquals(first.size(), lines.size());
    }

    @Test void aFallbackNamesEveryReason() {
        assertEquals("Scored from queues only: no previous complete cycle.", MeasuredInputs.basis(
                plan(ScoringMode.QUEUE_ONLY_FALLBACK, List.of("no previous complete cycle"), null)));
        assertEquals("Scored from queues only: missing A; missing B.", MeasuredInputs.basis(
                plan(ScoringMode.QUEUE_ONLY_FALLBACK, List.of("missing A", "missing B"), null)));
        assertTrue(MeasuredInputs.basis(plan(ScoringMode.SPEED_DEFICIT, List.of(), null)).contains("D03"));
    }

    @Test void theWindowIsTheRealLengthOfTheCycleBefore() {
        var speed = new SpeedSummary(OptionalDouble.empty(), 126, 126, 126, 0);
        AdaptivePlan plan = plan(ScoringMode.SPEED_DEFICIT, List.of(), speed);
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("Cycle 1 took 125.50 s: 120.00 s planned + 5.50 s hold. 126 samples were due, "
                    + "one per second.", MeasuredInputs.window(plan, Optional.of(new CompletedCycle(0, 120, 125.5))));
        } finally {
            Locale.setDefault(previous);
        }
        assertEquals("No cycle has been measured yet.", MeasuredInputs.window(plan, Optional.empty()));
    }
}
