package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.Allocator.Bound;
import atlas.Allocator.Share;
import atlas.PhaseInterval;
import atlas.ScoringConfig;
import atlas.ScoringMode;
import atlas.SpeedSummary;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** M5.8-A02: from what was observed to the greens, in every mode. */
class PlanExplanationTest {
    private static final long SECOND = TrafficSimulation.NANOS_PER_SECOND;

    private static ArmDemand queue(int waiting, Turn turn) {
        return new ArmDemand(waiting, 0, 0, Map.of(turn, 100));
    }

    /** Five from the north turn left and three from the south go straight on. */
    private static RoadScenario scenario() {
        Demand demand = Demand.USUAL.withSurge(new Surge(0, 1, 0))
                .withArm(Approach.NORTH, arm -> queue(5, Turn.LEFT))
                .withArm(Approach.SOUTH, arm -> queue(3, Turn.STRAIGHT))
                .withArm(Approach.EAST, arm -> queue(0, Turn.STRAIGHT))
                .withArm(Approach.WEST, arm -> queue(0, Turn.STRAIGHT));
        return ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withDemand(demand).build();
    }

    private static void assertGreens(PlanExplanation explanation, double... expected) {
        assertArrayEquals(expected, explanation.phases().stream()
                .mapToDouble(phase -> phase.interval().greenSeconds()).toArray(), 1e-9);
    }

    @ParameterizedTest
    @EnumSource(value = CycleMode.class, names = {"SINGLE", "FIXED"})
    void aPlanFromTheStartingQueueCountsWhoCouldGo(CycleMode mode) {
        DemoPlayback playback = scenario().playback(mode);
        PlanExplanation explanation = playback.explanation().orElseThrow();
        assertEquals(Optional.empty(), explanation.mode());
        assertEquals(Optional.empty(), explanation.scoring());
        assertEquals(List.of(), explanation.fallbackReasons());
        assertEquals(TimingConfig.DEFAULT, explanation.timing());
        assertEquals(100, explanation.greenBudget());

        PlanExplanation.Phase through = explanation.phases().get(0);
        assertEquals("NS thru", through.group().label());
        assertEquals(4, through.lanes().size());
        assertEquals(3, through.lanes().stream().mapToInt(PlanExplanation.Lane::queue).sum());
        assertEquals(3, through.interval().score());
        for (PlanExplanation.Lane lane : through.lanes()) {
            if (lane.lane().approach() == Approach.NORTH) assertEquals(0, lane.queue());
            assertEquals(lane.queue(), lane.score());
            assertEquals(OptionalInt.empty(), lane.queueOutside());
            assertEquals(Optional.empty(), lane.speed());
        }
        assertEquals(OptionalDouble.empty(), through.highestLaneScore());
        assertEquals(OptionalDouble.empty(), through.meanLaneScore());
        assertEquals(5, explanation.phases().get(1).lanes().stream().mapToInt(PlanExplanation.Lane::queue).sum());

        // 3 and 5 of 8 parts of 100 s. The empty phases need 15 s each, which leaves 70 s for 3 and 5 parts.
        assertGreens(explanation, 26.25, 43.75, 15, 15);
        List<Share> shares = explanation.shares(0);
        assertEquals(2, shares.size());
        assertEquals(37.5, shares.get(0).proportional(), 1e-9);
        assertEquals(26.25, shares.get(1).proportional(), 1e-9);
        assertEquals(Bound.MINIMUM, explanation.shares(2).getFirst().bound());
        assertEquals(playback.plan().intervals(),
                explanation.phases().stream().map(PlanExplanation.Phase::interval).toList());
        if (mode == CycleMode.SINGLE) return;
        playback.play();
        playback.advance(150 * SECOND);
        assertEquals(1, playback.cycleIndex());
        assertEquals(explanation, playback.explanation().orElseThrow(), "the plan is repeated");
    }

    @Test void anAdaptivePlanIsExplainedFromLaneToGreen() {
        List<SignalGroup> groups = scenario().phases();
        List<PhaseLane> lanes = PhaseLane.of(scenario().road(), groups);
        int[] queues = {20, 15, 10, 5};
        double[] speeds = {10, 20, 30, 40};
        List<LaneQueue> observed = new ArrayList<>();
        List<LaneCoverage> measured = new ArrayList<>();
        for (int i = 0; i < lanes.size(); i++) {
            observed.add(i < 4 ? new LaneQueue(queues[i] - 2, 2) : new LaneQueue(0, 0));
            measured.add(new LaneCoverage(lanes.get(i), i < 4
                    ? new SpeedSummary(OptionalDouble.of(speeds[i]), 120, 120, 0, 120)
                    : new SpeedSummary(OptionalDouble.empty(), 120, 120, 120, 0)));
        }
        AdaptivePlan plan = AdaptivePlan.of(groups, lanes, observed, measured, ScoringConfig.DEFAULT,
                TimingConfig.DEFAULT);
        PlanExplanation explanation = PlanExplanation.of(plan, groups, ScoringConfig.DEFAULT, TimingConfig.DEFAULT);
        assertEquals(Optional.of(ScoringMode.SPEED_DEFICIT), explanation.mode());
        assertEquals(Optional.of(ScoringConfig.DEFAULT), explanation.scoring());

        PlanExplanation.Phase first = explanation.phases().getFirst();
        assertEquals(4, first.lanes().size());
        double[] weights = {1.375, 1.25, 1.125, 1}; // 1 + 0.5 * (1 - V / 40)
        for (int i = 0; i < 4; i++) {
            PlanExplanation.Lane lane = first.lanes().get(i);
            assertEquals(queues[i], lane.queue());
            assertEquals(OptionalInt.of(2), lane.queueOutside());
            assertEquals(speeds[i], lane.speed().orElseThrow().speed().orElseThrow());
            assertEquals(weights[i], lane.weight().orElseThrow(), 1e-12);
            assertEquals(queues[i] * weights[i], lane.score(), 1e-12);
        }
        assertEquals(27.5, first.highestLaneScore().orElseThrow(), 1e-12);
        assertEquals(15.625, first.meanLaneScore().orElseThrow(), 1e-12);
        assertEquals(0.7 * 27.5 + 0.3 * 15.625, first.interval().score(), 1e-12);
        assertEquals(OptionalDouble.empty(), explanation.phases().get(1).lanes().getFirst().weight());
        assertGreens(explanation, 55, 15, 15, 15);
    }

    @Test void everyAdaptiveCycleIsExplainedByItsOwnPlan() {
        DemoPlayback playback = ScenarioDraft.of(RoadPreset.MAJOR_INTERSECTION.layout()).build()
                .playback(CycleMode.ADAPTIVE);
        playback.play();
        for (int cycle = 0; cycle < 4; cycle++) {
            while (playback.cycleIndex() < cycle) playback.advance(SECOND);
            AdaptivePlan plan = playback.adaptivePlan().orElseThrow();
            PlanExplanation explanation = playback.explanation().orElseThrow();
            assertEquals(Optional.of(plan.mode()), explanation.mode());
            assertEquals(plan.fallbackReasons(), explanation.fallbackReasons());
            assertEquals(cycle == 0, explanation.mode().orElseThrow() == ScoringMode.QUEUE_ONLY_FALLBACK);
            assertEquals(plan.lanes().size(),
                    explanation.phases().stream().mapToInt(phase -> phase.lanes().size()).sum());
            assertEquals(playback.plan().intervals().stream().map(PhaseInterval::greenSeconds).toList(),
                    explanation.allocation().greens(), "the same algorithm gives exactly the same greens");
            for (PlanExplanation.Phase phase : explanation.phases()) {
                double highest = phase.highestLaneScore().orElseThrow();
                double mean = phase.meanLaneScore().orElseThrow();
                assertEquals(0.7 * highest + 0.3 * mean, phase.interval().score(), 1e-9);
            }
        }
    }
}
