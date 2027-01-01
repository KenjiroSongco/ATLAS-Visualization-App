package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.SpeedSummary;
import atlas.road.Approach;
import atlas.road.RoadPreset;
import atlas.simulation.EvaluationCase.Arrival;
import atlas.simulation.EvaluationPlanner.Decision;
import atlas.simulation.SpeedSensors.Reception;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Runs of several policies on the same vehicles. */
class EvaluationCaseTest {
    private static final double STEP = ApproachTraffic.STEP;
    private static final long SECOND = TrafficSimulation.NANOS_PER_SECOND;
    private static final double MISSING = -1;

    private static RoadScenario scenario(VehiclePreset vehicles, int queue, int rate, long seed) {
        ArmDemand arm = new ArmDemand(queue, rate, rate, Map.of());
        return ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withScheme(PhaseScheme.SEQUENTIAL)
                .withVehicles(vehicles.mix())
                .withDemand(new Demand(Map.of(Approach.NORTH, arm, Approach.EAST, arm, Approach.SOUTH, arm,
                        Approach.WEST, arm), new Surge(0, 1, 0), seed)).build();
    }

    private static RoadScenario mixed(int queue, int rate, long seed) {
        return scenario(VehiclePreset.CITY_STREETS, queue, rate, seed);
    }

    static List<ControlPolicy> policies() {
        return List.of(ControlPolicy.fixed(), ControlPolicy.historical(0), ControlPolicy.d03(0, 0),
                ControlPolicy.d03(0.5, 0), ControlPolicy.d03(0.5, 20), ControlPolicy.d03(0.5, 100));
    }

    private static double[] greens(EvaluatedCycle cycle) {
        return cycle.plan().intervals().stream().mapToDouble(PhaseInterval::greenSeconds).toArray();
    }

    // The same simulation as in the playback

    @Test void theUsualPolicyPlaysExactlyLikeTheAdaptiveMode() {
        RoadScenario scenario = mixed(8, 500, 56);
        EvaluationRun run = new EvaluationCase(scenario, 300, 300).start(ControlPolicy.d03(0.5, 0));
        ContinuousRun adaptive = new ScenarioRuns(scenario).adaptive();
        for (int second = 0; second <= 300; second++) {
            run.advanceTo(second * SECOND);
            adaptive.advanceTo(second * SECOND);
            assertEquals(adaptive.plan(), run.plan(), "at " + second);
            assertEquals(adaptive.cycleIndex(), run.cycleIndex());
            assertEquals(adaptive.cycleNanos(), run.cycleNanos());
            assertEquals(adaptive.vehicles(), run.vehicles(), "at " + second);
            assertEquals(adaptive.waitingOutside(), run.waitingOutside());
        }
        assertTrue(run.cycleIndex() >= 2);
    }

    @Test void fixedSignalsAlwaysGiveEveryPhaseTheSameGreen() {
        EvaluationResult result = new EvaluationCase(mixed(10, 400, 54), 250, 250).run(ControlPolicy.fixed());
        assertTrue(result.cycles().size() >= 2);
        for (EvaluatedCycle cycle : result.cycles()) {
            assertArrayEquals(new double[] {25, 25, 25, 25}, greens(cycle));
            assertEquals(List.of(), cycle.fallbackReasons());
        }
    }

    // The same vehicles for everyone

    @Test void arrivalsAreReproducibleAndEndBeforeTheObservationDoes() {
        RoadScenario scenario = mixed(6, 900, 55);
        List<Arrival> arrivals = new EvaluationCase(scenario, 400, 800).arrivals();
        assertEquals(arrivals, new EvaluationCase(scenario, 400, 1200).arrivals());
        assertEquals(4 * 6, arrivals.stream().filter(arrival -> arrival.arrivalSeconds() == 0).count());
        assertTrue(arrivals.stream().allMatch(arrival -> arrival.arrivalSeconds() < 400));
        assertTrue(arrivals.stream().anyMatch(arrival -> arrival.arrivalSeconds() > 300),
                "not only those of a single cycle");
        List<Arrival> shorter = new EvaluationCase(scenario, 200, 800).arrivals();
        assertEquals(arrivals.stream().filter(arrival -> arrival.arrivalSeconds() < 200).toList(), shorter);
    }

    @ParameterizedTest
    @MethodSource("policies")
    void everyRunHasAllVehiclesOnceAndTheSameResultEachTime(ControlPolicy policy) {
        EvaluationCase input = new EvaluationCase(mixed(6, 360, 57), 150, 900);
        EvaluationResult result = input.run(policy);
        List<Arrival> arrivals = input.arrivals();
        assertEquals(arrivals.size(), result.trips().size());
        for (int i = 0; i < arrivals.size(); i++) {
            Arrival arrival = arrivals.get(i);
            VehicleTrip trip = result.trips().get(i);
            assertEquals(List.of(arrival.id(), arrival.approach(), arrival.turn(), arrival.inboundLane(),
                    arrival.type(), arrival.arrivalSeconds()),
                    List.of(trip.id(), trip.approach(), trip.turn(), trip.lane(), trip.type(), trip.arrivalSeconds()));
        }
        assertEquals(result, input.run(policy));
    }

    // Ending

    @Test void arrivalsStopAndTheRoadDrains() {
        EvaluationResult result = new EvaluationCase(mixed(4, 400, 54), 60, 900).run(ControlPolicy.fixed());
        assertTrue(result.complete());
        assertTrue(result.endSeconds() > 60 && result.endSeconds() < 900, "at " + result.endSeconds());
        double last = 0;
        for (VehicleTrip trip : result.trips()) {
            assertEquals(trip.exitSeconds().orElseThrow() - trip.arrivalSeconds(), trip.elapsedSeconds(), 1e-6);
            last = Math.max(last, trip.exitSeconds().orElseThrow());
        }
        assertEquals(last, result.endSeconds(), "it ends with the last vehicle");
    }

    @Test void aBacklogRemainsAtTheDeadline() {
        EvaluationResult result = new EvaluationCase(mixed(60, 600, 58), 60, 90).run(ControlPolicy.d03(0.5, 0));
        assertFalse(result.complete());
        assertEquals(90, result.endSeconds());
        assertTrue(result.trips().stream().anyMatch(VehicleTrip::waitingOutside));
        assertTrue(result.trips().stream().anyMatch(trip -> !trip.finished() && !trip.waitingOutside()));
        for (VehicleTrip trip : result.trips())
            if (!trip.finished()) assertEquals(90 - trip.arrivalSeconds(), trip.elapsedSeconds(), 1e-6);
    }

    /** The traffic takes over arrivals only as a step begins, and here there is no further step. */
    @Test void whoeverArrivesDuringTheLastStepIsNotForgotten() {
        for (long seed = 0; seed < 500; seed++) {
            EvaluationCase input = new EvaluationCase(scenario(VehiclePreset.CARS_ONLY, 0, 3600, seed), 10, 10);
            List<Arrival> late = input.arrivals().stream()
                    .filter(arrival -> arrival.arrivalSeconds() > 10 - STEP).toList();
            if (late.isEmpty()) continue;
            EvaluationResult result = input.run(ControlPolicy.fixed());
            assertEquals(input.arrivals().size(), result.trips().size());
            VehicleTrip trip = result.trips().stream().filter(other -> other.id() == late.getFirst().id())
                    .findFirst().orElseThrow();
            assertTrue(trip.waitingOutside());
            assertEquals(10 - late.getFirst().arrivalSeconds(), trip.externalWaitSeconds());
            return;
        }
        fail("no such arrival with any seed");
    }

    @Test void nobodyIsForgottenBeyondTheLatestThousand() {
        EvaluationCase input = new EvaluationCase(scenario(VehiclePreset.CARS_ONLY, 0, 600, 56), 2400, 4800);
        EvaluationResult result = input.run(ControlPolicy.fixed());
        assertTrue(result.trips().stream().filter(VehicleTrip::finished).count() > TripSample.MOST_TRIPS);
        Set<Integer> ids = new HashSet<>();
        result.trips().forEach(trip -> ids.add(trip.id()));
        assertEquals(input.arrivals().size(), ids.size());
    }

    // Cycles

    @Test void onlyCyclesThatTookTimeCount() {
        RoadScenario nobody = mixed(0, 0, 54);
        EvaluationResult whole = new EvaluationCase(nobody, 120, 500).run(ControlPolicy.fixed());
        assertEquals(List.of(), whole.trips());
        assertTrue(whole.complete());
        assertEquals(120, whole.endSeconds(), "the observation goes on without traffic");
        assertEquals(1, whole.cycles().size(), "the second one is only about to begin");
        assertTrue(whole.cycles().getFirst().complete());

        List<EvaluatedCycle> cycles = new EvaluationCase(nobody, 130, 500).run(ControlPolicy.fixed()).cycles();
        assertEquals(2, cycles.size());
        assertEquals(120, cycles.getLast().startSeconds());
        assertEquals(10, cycles.getLast().elapsedSeconds());
        assertFalse(cycles.getLast().complete());
        assertEquals(List.of(0.0, 0.0, 0.0, 0.0), cycles.getFirst().overruns());
    }

    // Sensors

    @Test void withoutAnySpeedEveryPlanUsesQueuesOnly() {
        EvaluationCase input = new EvaluationCase(mixed(20, 700, 54), 400, 400);
        EvaluationResult blind = input.run(ControlPolicy.d03(0.5, 100));
        assertTrue(blind.cycles().size() >= 3);
        assertEquals(List.of("no previous complete cycle"), blind.cycles().getFirst().fallbackReasons());
        for (EvaluatedCycle cycle : blind.cycles().subList(1, blind.cycles().size()))
            assertTrue(cycle.fallbackReasons().getFirst().startsWith("missing speed for "));
        EvaluationResult queueOnly = input.run(ControlPolicy.d03(0, 0));
        assertEquals(queueOnly.trips(), blind.trips());
        for (int i = 0; i < blind.cycles().size(); i++)
            assertArrayEquals(greens(queueOnly.cycles().get(i)), greens(blind.cycles().get(i)));
    }

    @Test void lossOfSamplesIsReproducibleAndHasTheRightSize() {
        RoadScenario scenario = mixed(0, 0, 54);
        List<PhaseLane> lanes = PhaseLane.of(scenario.road(), scenario.phases());
        Reception some = SpeedLoss.of(20, 54);
        Reception again = SpeedLoss.of(20, 54);
        Reception other = SpeedLoss.of(20, 55);
        int lost = 0;
        int different = 0;
        int samples = 0;
        for (int cycle = 0; cycle < 15; cycle++)
            for (int second = 0; second < 120; second++)
                for (PhaseLane lane : lanes) {
                    boolean arrives = some.arrives(cycle, second, lane);
                    assertEquals(arrives, again.arrives(cycle, second, lane));
                    assertFalse(SpeedLoss.of(100, 54).arrives(cycle, second, lane));
                    if (!arrives) lost++;
                    if (arrives != other.arrives(cycle, second, lane)) different++;
                    samples++;
                }
        assertEquals(0.2, (double) lost / samples, 0.02);
        assertEquals(0.32, (double) different / samples, 0.03, "as for independent losses");
        assertSame(Reception.IDEAL, SpeedLoss.of(0, 54));
    }

    // Plans, with numbers typed in by hand

    private static Decision historical(int[] onRoad, double... kmh) {
        RoadScenario scenario = mixed(0, 0, 54);
        List<PhaseLane> lanes = PhaseLane.of(scenario.road(), scenario.phases());
        assertEquals(8, lanes.size(), "two for each phase");
        List<LaneQueue> queues = new ArrayList<>(Collections.nCopies(8, new LaneQueue(0, 0)));
        for (int i = 0; i < onRoad.length; i++) queues.set(i, new LaneQueue(onRoad[i], 0));
        List<LaneCoverage> measured = new ArrayList<>();
        for (int i = 0; i < 8 && kmh.length > 0; i++)
            measured.add(new LaneCoverage(lanes.get(i), i >= kmh.length || kmh[i] == MISSING
                    ? new SpeedSummary(OptionalDouble.empty(), 120, 120, 120, 0)
                    : new SpeedSummary(OptionalDouble.of(kmh[i]), 120, 120, 0, 120)));
        return new EvaluationPlanner(scenario.phases(), lanes, ControlPolicy.historical(0)).plan(queues, measured);
    }

    private static void assertScores(Decision decision, double... expected) {
        assertArrayEquals(expected,
                decision.plan().intervals().stream().mapToDouble(PhaseInterval::score).toArray(), 1e-12);
    }

    @Test void theOriginalFormulaScoresEachLane() {
        // 0.8 * 10 + 0.2 * 20 / 40 = 8.1 and 0.8 * 5 + 0.2 = 4.2, and then 0.7 * 8.1 + 0.3 * 6.15.
        // The empty lane from the east gets 0.2 for its speed, and lanes without a speed get 0.
        Decision decision = historical(new int[] {10, 5}, 20, 40, 60);
        assertEquals(List.of(), decision.fallbackReasons());
        assertScores(decision, 7.515, 0.7 * 0.2 + 0.3 * 0.1, 0, 0);
        assertEquals(120, decision.plan().cycleSeconds(), 1e-6);
    }

    @Test void theOriginalFormulaFallsBackLikeTheAdaptiveMode() {
        Decision first = historical(new int[] {10, 5});
        assertEquals(List.of("no previous complete cycle"), first.fallbackReasons());
        assertScores(first, 0.7 * 10 + 0.3 * 7.5, 0, 0, 0);
        Decision missing = historical(new int[] {10, 5}, 20, MISSING, 60);
        assertEquals(1, missing.fallbackReasons().size());
        assertTrue(missing.fallbackReasons().getFirst().startsWith("missing speed for "));
        assertScores(missing, 0.7 * 10 + 0.3 * 7.5, 0, 0, 0);
    }

    @Test void impossibleSettingsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> ControlPolicy.d03(1.1, 0));
        assertThrows(IllegalArgumentException.class, () -> ControlPolicy.d03(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> ControlPolicy.d03(0.5, 101));
        assertThrows(IllegalArgumentException.class, () -> ControlPolicy.historical(-1));
        assertThrows(IllegalArgumentException.class, () -> new ControlPolicy(
                ControlPolicy.Method.FIXED, OptionalDouble.of(0.5), 0));
        assertThrows(IllegalArgumentException.class, () -> new ControlPolicy(
                ControlPolicy.Method.D03, OptionalDouble.empty(), 0));
        RoadScenario scenario = mixed(0, 0, 54);
        assertThrows(IllegalArgumentException.class, () -> new EvaluationCase(scenario, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> new EvaluationCase(scenario, 10, 9));
    }
}
