package atlas;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class SpeedSummaryTest {
    /** A sample is the speeds of every vehicle seen in one second. */
    private static List<List<Double>> repeat(int times, Double... speeds) {
        return new ArrayList<>(Collections.nCopies(times, List.of(speeds)));
    }

    private static SpeedSummary summary(int expected, List<List<Double>> received) {
        return SpeedSummary.from(expected, received);
    }

    @Test void t28cEmptyRoadSamplesCountTowardCoverage() {
        var received = repeat(60, 20.0);
        received.addAll(repeat(60));
        var s = summary(120, received);
        assertEquals(20, s.speed().getAsDouble(), 1e-9);
        assertEquals(120, s.expectedSamples());
        assertEquals(120, s.validSamples());
        assertEquals(60, s.emptySamples());
        assertEquals(0, s.dropouts());
        assertEquals(60, s.vehicleObservations());
    }

    @Test void t28dDropoutsLowerCoverage() {
        var s = summary(120, repeat(60, 20.0));
        assertEquals(20, s.speed().getAsDouble(), 1e-9);
        assertEquals(60, s.validSamples());
        assertEquals(0, s.emptySamples());
        assertEquals(60, s.dropouts());
    }

    @Test void t28eNoVehiclesMeansNoSpeedButCoverageDiffers() {
        var dropped = summary(120, List.of());
        var empty = summary(120, repeat(120));
        assertTrue(dropped.speed().isEmpty());
        assertTrue(empty.speed().isEmpty());
        assertEquals(0, dropped.validSamples());
        assertEquals(120, dropped.dropouts());
        assertEquals(120, empty.validSamples());
        assertEquals(120, empty.emptySamples());
        assertEquals(0, empty.dropouts());
        for (SpeedSummary s : List.of(dropped, empty)) {
            var result = SpeedDeficitScorer.score(
                    List.of(new TrafficObservation("N", 4, s.speed())),
                    ScoringConfig.DEFAULT, true);
            assertTrue(result.fallbackApplied());
        }
    }

    @Test void t28fInvalidMeasurementsAreRejected() {
        for (Double bad : new Double[] {-1.0, Double.NaN, Double.POSITIVE_INFINITY, null}) {
            List<List<Double>> received = new ArrayList<>(repeat(2, 20.0));
            received.add(Arrays.asList(10.0, bad));
            assertThrows(IllegalArgumentException.class, () -> summary(120, received));
        }
        assertThrows(IllegalArgumentException.class,
                () -> summary(120, Arrays.asList(List.of(1.0), null)));
        assertThrows(IllegalArgumentException.class, () -> summary(120, null));
    }

    @Test void t29PoolsVehiclesAcrossSamples() {
        var samples = List.of(List.of(0.0), List.of(0.0), List.of(40.0), List.of(40.0));
        assertEquals(20, summary(4, samples).speed().getAsDouble(), 1e-9);

        var uneven = List.of(Collections.nCopies(10, 0.0), List.of(40.0));
        var s = summary(2, uneven);
        assertEquals(40.0 / 11, s.speed().getAsDouble(), 1e-9);
        assertEquals(11, s.vehicleObservations());
    }

    @Test void t33HugeSamplesDoNotOverflow() {
        assertEquals(1e308, summary(2, repeat(2, 1e308)).speed().getAsDouble());
    }

    @Test void t31PerSecondSamplesThroughToTheTimeline() {
        String[] labels = {"North", "East", "South", "West"};
        int[] queues = {20, 10, 10, 8};
        double[] speeds = {20, 40, 0, 40};
        List<TrafficObservation> observations = new ArrayList<>();
        for (int i = 0; i < 4; i++)
            observations.add(new TrafficObservation(labels[i], queues[i],
                    summary(120, repeat(120, speeds[i])).speed()));
        var result = SpeedDeficitScorer.score(observations, ScoringConfig.DEFAULT, true);
        CyclePlan plan = CyclePlan.from(result.phases(), TimingConfig.DEFAULT);
        double[][] expected = {{0, 42.5}, {47.5, 64.5}, {69.5, 95}, {100, 115}};
        for (int i = 0; i < 4; i++) {
            assertEquals(expected[i][0], plan.intervals().get(i).greenStart(), 1e-6);
            assertEquals(expected[i][1], plan.intervals().get(i).greenEnd(), 1e-6);
        }
        assertEquals(120, plan.cycleSeconds(), 1e-6);
    }

    /** T34, partial: only the sample count. There is no multi-cycle loop to test the window or Q. */
    @Test void t34PartialExpectedSampleCountMatchesCycleSeconds() {
        var custom = new TimingConfig(90, 5, 15, 80);
        assertEquals(90, SpeedSummary.expectedSamples(custom.cycle()));
        assertEquals(120, SpeedSummary.expectedSamples(TimingConfig.DEFAULT.cycle()));
    }

    @Test void expectedSamplesRejectsCyclesThatAreNotWholeSeconds() {
        for (double bad : new double[] {90.5, 0, -120, Double.NaN, Double.POSITIVE_INFINITY, 3e9})
            assertThrows(IllegalArgumentException.class, () -> SpeedSummary.expectedSamples(bad));
    }

    @Test void moreSamplesThanExpectedAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> summary(1, repeat(2, 1.0)));
        assertThrows(IllegalArgumentException.class, () -> summary(0, List.of()));
    }

    @Test void inconsistentCountsCannotBeConstructed() {
        var none = OptionalDouble.empty();
        var some = OptionalDouble.of(20);
        // speed, expected, valid, empty, vehicles
        assertInconsistent(none, 0, 0, 0, 0);
        assertInconsistent(none, 10, -1, 0, 0);
        assertInconsistent(none, 10, 11, 11, 0);
        assertInconsistent(none, 10, 5, 6, 0);
        assertInconsistent(none, 10, 5, -1, 6);
        assertInconsistent(some, 10, 5, 0, 4);   // fewer vehicles than occupied samples
        assertInconsistent(some, 10, 5, 5, 3);   // vehicles without an occupied sample
        assertInconsistent(none, 10, 5, 0, 5);   // vehicles but no speed
        assertInconsistent(some, 10, 5, 5, 0);   // speed but no vehicles
        assertInconsistent(OptionalDouble.of(-1), 10, 5, 0, 5);
        assertThrows(IllegalArgumentException.class, () -> new SpeedSummary(null, 1, 0, 0, 0));
    }

    private static void assertInconsistent(OptionalDouble speed, int expected, int valid,
                                           int empty, long vehicles) {
        assertThrows(IllegalArgumentException.class,
                () -> new SpeedSummary(speed, expected, valid, empty, vehicles));
    }
}
