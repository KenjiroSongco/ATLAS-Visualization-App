package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.ScoringConfig;
import atlas.ScoringMode;
import atlas.SpeedSummary;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.RoadPreset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/** From lane queues and speeds to a plan, with numbers typed in by hand. */
class AdaptivePlanTest {
    private static final double MISSING = -1;
    private static final RoadScenario SCENARIO = ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).build();
    /** The first four belong to "NS thru": two lanes from the north and two from the south. */
    private static final List<PhaseLane> LANES = PhaseLane.of(SCENARIO.road(), SCENARIO.phases());
    private static final int[] QUEUES = {20, 15, 10, 5};
    private static final double[] SPEEDS = {10, 20, 30, 40};

    /** Lanes that are not given have no queue. */
    private static List<LaneQueue> queues(int... onRoad) {
        List<LaneQueue> queues = new ArrayList<>(Collections.nCopies(LANES.size(), new LaneQueue(0, 0)));
        for (int i = 0; i < onRoad.length; i++) queues.set(i, new LaneQueue(onRoad[i], 0));
        return queues;
    }

    /** Lanes that are not given have no speed. */
    private static List<LaneCoverage> speeds(double... kmh) {
        List<LaneCoverage> measured = new ArrayList<>();
        for (int i = 0; i < LANES.size(); i++) {
            boolean missing = i >= kmh.length || kmh[i] == MISSING;
            measured.add(new LaneCoverage(LANES.get(i), missing
                    ? new SpeedSummary(OptionalDouble.empty(), 120, 120, 120, 0)
                    : new SpeedSummary(OptionalDouble.of(kmh[i]), 120, 120, 0, 120)));
        }
        return measured;
    }

    private static AdaptivePlan plan(List<LaneQueue> queues, List<LaneCoverage> measured, double alpha) {
        return AdaptivePlan.of(SCENARIO.phases(), LANES, queues, measured, new ScoringConfig(40, alpha),
                TimingConfig.DEFAULT);
    }

    private static void assertPhaseScores(AdaptivePlan plan, double... expected) {
        assertArrayEquals(expected, plan.plan().intervals().stream().mapToDouble(PhaseInterval::score).toArray(),
                1e-12);
    }

    private static List<Double> laneScores(AdaptivePlan plan) {
        return plan.lanes().stream().limit(QUEUES.length).map(AdaptivePlan.Lane::score).toList();
    }

    @Test void everyLaneOfAPhaseIsListedOnceEvenIfItServesTwoOfItsTurns() {
        assertEquals(LANES.size(), new HashSet<>(LANES).size());
        assertEquals(List.of("NS thru, North lane 1", "NS thru, North lane 2", "NS thru, South lane 1",
                "NS thru, South lane 2", "NS left, North lane 1", "NS left, South lane 1"),
                LANES.stream().limit(6).map(PhaseLane::label).toList());
        assertEquals(12, LANES.size());
    }

    /** A01. */
    @Test void theFirstCycleUsesQueuesOnlyWhateverAlphaIs() {
        for (double alpha : new double[] {0, 0.5}) {
            AdaptivePlan plan = plan(queues(QUEUES), List.of(), alpha);
            assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK, plan.mode());
            assertEquals(List.of("no previous complete cycle"), plan.fallbackReasons());
            assertEquals(List.of(20.0, 15.0, 10.0, 5.0), laneScores(plan));
            assertPhaseScores(plan, 17.75, 0, 0, 0); // the lanes are combined in the same way
            assertTrue(plan.lanes().stream().allMatch(lane -> lane.speed().isEmpty()));
        }
    }

    /** A01. */
    @Test void oneMissingSpeedMakesEveryLaneFallBack() {
        double[] speeds = SPEEDS.clone();
        speeds[1] = MISSING;
        for (double alpha : new double[] {0, 0.5}) {
            AdaptivePlan plan = plan(queues(QUEUES), speeds(speeds), alpha);
            assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK, plan.mode());
            assertEquals(List.of("missing speed for NS thru, North lane 2 (queue 15)"), plan.fallbackReasons());
            assertEquals(List.of(20.0, 15.0, 10.0, 5.0), laneScores(plan));
        }
    }

    @Test void aLaneWithoutAQueueMayLackASpeed() {
        AdaptivePlan plan = plan(queues(20, 0, 10, 5), speeds(10, MISSING, 30, 40), 0.5);
        assertEquals(ScoringMode.SPEED_DEFICIT, plan.mode());
        assertEquals(List.of(), plan.fallbackReasons());
        assertEquals(List.of(27.5, 0.0, 11.25, 5.0), laneScores(plan));
        assertEquals(ScoringMode.CONFIGURED_QUEUE_ONLY, plan(queues(QUEUES), speeds(SPEEDS), 0).mode());
    }

    /** A03. */
    @Test void thePhaseScoreIsMostlyThatOfItsBusiestLane() {
        assertEquals(23.9375, AdaptivePlan.combined(27.5, 18.75, 11.25, 5), 1e-12);
        AdaptivePlan plan = plan(queues(QUEUES), speeds(SPEEDS), 0.5);
        assertEquals(List.of(27.5, 18.75, 11.25, 5.0), laneScores(plan));
        assertPhaseScores(plan, 23.9375, 0, 0, 0);
        assertEquals(120, plan.plan().cycleSeconds(), 1e-6);
        assertEquals(LANES, plan.lanes().stream().map(AdaptivePlan.Lane::lane).toList(), "also the empty ones");
    }

    @Test void aSingleLaneKeepsItsExactScore() {
        for (double score : new double[] {0, 0.1, 8.7, 1 / 3.0, 27.5})
            assertEquals(score, AdaptivePlan.combined(score));
    }

    @Test void theBacklogOutsideCountsButIsShownOnItsOwn() {
        List<LaneQueue> queues = queues();
        queues.set(0, new LaneQueue(12, 8));
        AdaptivePlan.Lane lane = plan(queues, speeds(40), 0.5).lanes().getFirst();
        assertEquals(new AdaptivePlan.Lane(LANES.getFirst(), 12, 8,
                Optional.of(speeds(40).getFirst().speed()), 20), lane);
        assertEquals(20, lane.queue());
        assertEquals(Approach.NORTH, lane.lane().approach());
    }
}
