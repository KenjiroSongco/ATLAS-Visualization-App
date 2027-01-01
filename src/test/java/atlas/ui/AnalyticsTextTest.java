package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import atlas.Allocator;
import atlas.Allocator.Bound;
import atlas.Allocator.Share;
import atlas.ScoredPhase;
import atlas.ScoringConfig;
import atlas.ScoringMode;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.Turn;
import atlas.simulation.PlanExplanation;
import atlas.simulation.RunEvent;
import atlas.simulation.RunEvent.Kind;
import atlas.simulation.TrafficTotals;
import atlas.simulation.TripSample;
import atlas.simulation.VehicleTrip;
import atlas.simulation.VehicleType;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/** The words and numbers of Analytics Studio. JavaFX is never started. */
class AnalyticsTextTest {
    private static final TrafficTotals TOTALS =
            new TrafficTotals(1240, 20, 30, 1190, 12, 8, 3100, 2480, 1240, 6200, 620, 9000, 4000);
    private static final TrafficTotals NOBODY = new TrafficTotals(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    private static PlanExplanation explanation(ScoringMode mode, String... reasons) {
        var phases = List.of(new ScoredPhase("A", 1), new ScoredPhase("B", 1));
        Optional<ScoringConfig> scoring = mode == null ? Optional.empty() : Optional.of(ScoringConfig.DEFAULT);
        return new PlanExplanation(Optional.ofNullable(mode), scoring, List.of(reasons), TimingConfig.DEFAULT,
                List.of(), Allocator.trace(phases, TimingConfig.DEFAULT));
    }

    @Test void queuedIsOutsidePlusSlow() {
        assertEquals(List.of("All", "1,240", "20", "30", "1,190", "12", "32"), AnalyticsText.traffic("All", TOTALS));
    }

    @Test void waitingOutsideAndBeingSlowAreNeverAddedUp() {
        assertEquals(List.of(
                List.of("Waiting outside", "3,100.0 s", "2.5 s"),
                List.of("Slow on road, up to 5 km/h", "2,480.0 s", "2.0 s"),
                List.of("   of which standing still", "1,240.0 s", "1.0 s"),
                List.of("Moving on road", "6,200.0 s", "5.0 s"),
                List.of("Stops on road", "620", "0.5")), AnalyticsText.times(TOTALS));
    }

    @Test void nothingIsMadeUpWithoutVehicles() {
        for (List<String> row : AnalyticsText.times(NOBODY)) assertEquals("—", row.getLast());
        assertEquals("—", AnalyticsText.seconds(OptionalDouble.empty()));
        assertEquals("Throughput — vehicles/h", AnalyticsText.throughput(OptionalDouble.empty()));
        assertEquals("No vehicle has completed its trip yet.", AnalyticsText.sample(sample(0, true), 0));
    }

    private static TripSample sample(int trips, boolean wholeRun) {
        return new TripSample(trips, wholeRun, OptionalDouble.empty(), OptionalDouble.empty(),
                OptionalDouble.empty(), OptionalDouble.empty());
    }

    @Test void theSampleSaysWhichTripsItHas() {
        assertEquals("All values: 40 completed trips. P50 and P95 use at most the latest 1,000.",
                AnalyticsText.sample(sample(40, true), 40));
        assertEquals("Mean: 1,190 completed trips. P50 and P95: only the latest 1,000.",
                AnalyticsText.sample(sample(1000, false), 1190));
    }

    @Test void everyWayOfScoringIsNamed() {
        assertTrue(AnalyticsText.basis(explanation(null)).startsWith("Planned once from the starting queue."));
        String model = AnalyticsText.basis(explanation(ScoringMode.SPEED_DEFICIT));
        assertTrue(model.startsWith("D03, experimental."), model);
        assertTrue(model.contains("from 1 at 40 km/h or more to 1.50 at 0 km/h"), model);
        assertEquals("Queue-only fallback for every lane: missing A; missing B.",
                AnalyticsText.basis(explanation(ScoringMode.QUEUE_ONLY_FALLBACK, "missing A", "missing B")));
        assertTrue(AnalyticsText.basis(explanation(ScoringMode.CONFIGURED_QUEUE_ONLY)).contains("sensitivity is 0"));
    }

    @Test void theBoundsComeFromTheTiming() {
        assertTrue(AnalyticsText.bounds(explanation(null))
                .startsWith("110.0 s of green are shared by score. Each phase gets 15 to 80 s."));
    }

    @Test void aRoundSaysWhatHappenedToTheShare() {
        assertEquals(List.of("1", "100.0", "9.5", "15.0", "Raised to minimum"),
                AnalyticsText.round(1, 100, new Share(9.5, 15, Bound.MINIMUM, false, true)));
        assertEquals(List.of("2", "85.0", "—", "15.0", "Settled before"),
                AnalyticsText.round(2, 85, new Share(15, 15, Bound.MINIMUM, true, true)));
        assertEquals("Shared again", AnalyticsText.outcome(new Share(30, 30, Bound.NONE, false, false)));
        assertEquals("Final", AnalyticsText.outcome(new Share(30, 30, Bound.NONE, false, true)));
        assertEquals("Above maximum, shared again",
                AnalyticsText.outcome(new Share(90, 80, Bound.MAXIMUM, false, false)));
    }

    @Test void aVehicleOutsideHasOnlyItsWait() {
        var trip = new VehicleTrip(7, Approach.NORTH, Turn.LEFT, 0, VehicleType.CAR, 10, OptionalDouble.empty(),
                OptionalDouble.empty(), 12.5, 0, 0, 0, 0, OptionalDouble.empty());
        assertEquals(List.of("7", "North left", "Car", "Outside", "12.5", "0.0", "0.0", "0.0", "0"),
                AnalyticsText.vehicle(trip));
        assertEquals("SUV", AnalyticsText.one(VehicleType.SUV));
    }

    @Test void anEventSaysWhetherItIsOver() {
        assertEquals(List.of("Cycle", "2", "—", "120.00", "3.50", "In progress."), AnalyticsText.event(
                new RunEvent(Kind.CYCLE, 1, Optional.empty(), 120, 3.5, true, List.of())));
        assertEquals(List.of("Clearance overrun", "1", "NS left", "60.00", "1.25",
                "All red was held until the junction was clear."), AnalyticsText.event(
                        new RunEvent(Kind.CLEARANCE_OVERRUN, 0, Optional.of("NS left"), 60, 1.25, false, List.of())));
        assertEquals("Scored from queues only: a reason.", AnalyticsText.event(
                new RunEvent(Kind.FALLBACK, 0, Optional.empty(), 0, 120, false, List.of("a reason"))).getLast());
    }

    @Test void zeroHasNoSign() {
        assertEquals("0.0 s", AnalyticsText.seconds(-1.0 / 64));
        assertEquals("-0.1 s", AnalyticsText.seconds(-0.1));
    }

    @Test void numbersLookTheSameInEveryLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("1,234.5 s", AnalyticsText.seconds(1234.5));
            assertEquals("1,234", AnalyticsText.count(1234));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
