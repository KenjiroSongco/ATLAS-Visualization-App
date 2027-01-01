package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.CyclePlan;
import atlas.ScoringMode;
import atlas.SpeedSummary;
import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.DemandSchedule.Trip;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.SignalStatus.Stage;
import atlas.simulation.SpeedSensors.Reception;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Several cycles in a row, with a fixed plan or new ones. */
class ContinuousRunTest {
    private static final double STEP = ApproachTraffic.STEP;
    private static final long STEP_NANOS = JunctionRun.STEP_NANOS;
    private static final int STEPS_PER_SECOND = TrafficSimulation.STEPS_PER_SECOND;
    private static final long SECOND = TrafficSimulation.NANOS_PER_SECOND;
    /** Never a whole number of simulation steps. */
    private static final long FRAME = 16_666_667;
    /** The greens of a road without traffic are equal, so nothing here depends on rounding. */
    private static final Demand NOBODY = everywhere(new ArmDemand(0, 0, 0, Map.of()));
    private static final Demand FLOOD = everywhere(
            new ArmDemand(ArmDemand.MAX_QUEUE, ArmDemand.MAX_RATE, ArmDemand.MAX_RATE, Map.of()));

    private static Demand everywhere(ArmDemand arm) {
        return new Demand(Map.of(Approach.NORTH, arm, Approach.EAST, arm, Approach.SOUTH, arm, Approach.WEST, arm),
                new Surge(0, 1, 0), 7);
    }

    private static Demand onlyNorthStraight(int queue) {
        return NOBODY.withArm(Approach.NORTH, arm -> new ArmDemand(queue, 0, 0, Map.of(Turn.STRAIGHT, 100)));
    }

    private static RoadScenario residential(Demand demand) {
        return ScenarioDraft.of(RoadPreset.RESIDENTIAL.layout()).withDemand(demand).build();
    }

    private static RoadScenario mixed(long seed) {
        return ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withVehicles(VehiclePreset.CITY_STREETS.mix())
                .withDemand(Demand.USUAL.withSeed(seed)).build();
    }

    /** One step at a time until the next cycle begins. */
    private static void toNextCycle(ContinuousRun run) {
        int cycle = run.cycleIndex();
        long last = run.nanos() + 400 * SECOND;
        while (run.cycleIndex() == cycle) {
            assertTrue(run.nanos() < last, "cycle " + cycle + " does not end");
            run.advanceTo((run.nanos() / STEP_NANOS + 1) * STEP_NANOS);
        }
    }

    private static void assertSame(DemoPlayback expected, DemoPlayback actual, String what) {
        assertEquals(expected.nanos(), actual.nanos(), what);
        assertEquals(expected.state(), actual.state(), what);
        assertEquals(expected.cycleIndex(), actual.cycleIndex(), what);
        assertEquals(expected.cycleSeconds(), actual.cycleSeconds(), what);
        assertEquals(expected.signal(), actual.signal(), what);
        assertEquals(expected.vehicles(), actual.vehicles(), what);
        assertEquals(expected.waitingOutside(), actual.waitingOutside(), what);
        assertEquals(expected.previousCycle(), actual.previousCycle(), what);
        assertEquals(expected.adaptivePlan(), actual.adaptivePlan(), what);
        assertEquals(expected.coverage(), actual.coverage(), what);
    }

    // Playing on

    @Test void theFixedModeStartsLikeASingleCycleAndThenRepeatsItsPlan() {
        var runs = new ScenarioRuns(mixed(21));
        var single = runs.get();
        var fixed = runs.fixed();
        while (!single.complete()) {
            single.advanceTo(single.nanos() + SECOND / 2);
            fixed.advanceTo(single.nanos());
            assertEquals(single.vehicles(), fixed.vehicles());
        }
        CyclePlan plan = single.plan();
        for (int cycle = 1; cycle <= 3; cycle++) {
            assertEquals(cycle, fixed.cycleIndex());
            assertEquals(0, fixed.cycleNanos());
            assertEquals(Stage.GREEN, fixed.signal().stage());
            assertEquals(plan.intervals().getFirst(), fixed.signal().phase());
            assertEquals(plan, fixed.plan());
            assertTrue(fixed.adaptivePlan().isEmpty());
            toNextCycle(fixed);
        }
    }

    @ParameterizedTest
    @EnumSource(value = CycleMode.class, names = {"FIXED", "ADAPTIVE"})
    void trafficGoesOnFromCycleToCycle(CycleMode mode) {
        var runs = new ScenarioRuns(mixed(3));
        ContinuousRun run = mode == CycleMode.FIXED ? runs.fixed() : runs.adaptive();
        Map<Integer, Double> fronts = new HashMap<>();
        run.traffic().cars().forEach(car -> fronts.put(car.id, car.front));
        Set<Integer> entered = new HashSet<>();
        double cycleStart = 0;
        int cycle = 0;
        for (int step = 1; run.cycleIndex() < 4; step++) {
            double overrun = run.overruns().stream().mapToDouble(Double::doubleValue).sum();
            SignalStatus signal = run.signal();
            run.advanceTo(step * STEP_NANOS);
            String what = mode + " at " + step * STEP;
            Map<Integer, Double> now = new HashMap<>();
            for (ScenarioCar car : run.traffic().cars()) {
                now.put(car.id, car.front);
                double before = fronts.getOrDefault(car.id, ApproachTraffic.ENTRY);
                assertTrue(car.front >= before && car.front < before + 0.3, () -> what + ": " + car.id + " jumps");
                if (car.pastStopLine() && entered.add(car.id))
                    assertEquals(SignalAspect.GREEN, signal.aspect(car.approach(), car.movement().turn()), what);
            }
            fronts.keySet().removeAll(now.keySet());
            fronts.values().forEach(front -> assertTrue(front > 100, what + ": somebody vanished at " + front));
            fronts.clear();
            fronts.putAll(now);

            if (run.cycleIndex() == cycle) continue;
            assertTrue(run.traffic().junctionClear(), what);
            CompletedCycle done = run.previousCycle().orElseThrow();
            assertEquals(cycle, done.index());
            assertEquals(step * STEP - cycleStart, done.realizedSeconds(), what);
            assertEquals(120, done.plannedSeconds(), 1e-6);
            assertEquals(done.realizedSeconds() - done.plannedSeconds(), overrun, STEP + 1e-6, what);
            cycleStart = step * STEP;
            cycle++;
        }
        assertTrue(cycleStart > 300, "beyond the vehicles of a single cycle");
    }

    @Test void nobodyIsLostOrDuplicatedInHeavyTraffic() {
        RoadScenario scenario = residential(FLOOD);
        var run = new ScenarioRuns(scenario).adaptive();
        List<ArmArrivals> arrivals = DemandSchedule.arrivals(scenario.road(), scenario.vehicles(),
                scenario.demand(), Double.POSITIVE_INFINITY);
        Trip[] next = arrivals.stream().map(ArmArrivals::next).toArray(Trip[]::new);
        int due = 0;
        Set<Integer> seen = new HashSet<>();
        run.traffic().cars().forEach(car -> seen.add(car.id));
        for (int step = 1; step <= 400 * STEPS_PER_SECOND; step++) {
            run.advanceTo(step * STEP_NANOS);
            List<ScenarioCar> cars = run.traffic().cars();
            cars.forEach(car -> seen.add(car.id));
            for (int arm = 0; arm < next.length; arm++)
                for (; next[arm].arrival() <= (step - 1) * STEP; next[arm] = arrivals.get(arm).next()) due++;
            assertEquals(due, seen.size() + run.waitingOutside(), "at " + step * STEP);
            assertEquals(cars.size(), cars.stream().map(car -> car.id).distinct().count());
            assertTrue(cars.size() < 300, "those who have left are forgotten");
        }
        assertTrue(run.cycleIndex() >= 2);
        assertTrue(run.adaptivePlan().orElseThrow().lanes().stream().anyMatch(lane -> lane.queue() > 0));
        assertTrue(due > 4 * 400, "arrivals go on after 300 s");
    }

    // Playback

    @ParameterizedTest
    @EnumSource(value = CycleMode.class, names = {"FIXED", "ADAPTIVE"})
    void speedAndFrameRateMakeNoDifference(CycleMode mode) {
        DemoPlayback slow = mixed(5).playback(mode);
        DemoPlayback fast = mixed(5).playback(mode);
        while (fast.speed() != 4) fast.cycleSpeed();
        slow.play();
        fast.play();
        while (fast.cycleIndex() < 3) {
            for (int i = 0; i < 4; i++) slow.advance(FRAME);
            fast.advance(FRAME);
            assertSame(fast, slow, mode + " at " + fast.seconds());
        }
        assertEquals(State.PLAYING, fast.state(), "never complete");
    }

    @Test void theRestOfAFrameOrSecondCarriesOverIntoTheNextCycle() {
        DemoPlayback playback = residential(NOBODY).playback(CycleMode.ADAPTIVE);
        playback.play();
        playback.advance(119 * SECOND + SECOND / 2);
        playback.advance(SECOND * 3 / 4);
        assertEquals(1, playback.cycleIndex());
        assertEquals(0.25, playback.cycleSeconds());
        assertEquals(0.25, playback.planSeconds(), 1e-9);
        assertEquals(120.25, playback.seconds());
        assertEquals(State.PLAYING, playback.state());
        playback.advance(119 * SECOND + SECOND / 4);
        playback.stepSecond();
        assertEquals(State.PAUSED, playback.state());
        assertEquals(2, playback.cycleIndex());
        assertEquals(0.5, playback.cycleSeconds());
        playback.advance(SECOND);
        assertEquals(240.5, playback.seconds(), "paused");
        playback.play();
        playback.advance(121 * SECOND);
        assertEquals(3, playback.cycleIndex());
        assertEquals(1.5, playback.cycleSeconds());
        assertEquals(new CompletedCycle(2, playback.plan().cycleSeconds(), 120),
                playback.previousCycle().orElseThrow());
    }

    @Test void nextPhaseGoesFromTheLastPhaseToTheFirstGreenOfTheNextCycle() {
        DemoPlayback playback = residential(NOBODY).playback(CycleMode.FIXED);
        for (int i = 1; i <= 9; i++) {
            playback.nextPhase();
            assertEquals(State.PAUSED, playback.state());
            assertEquals(i / 4, playback.cycleIndex());
            assertEquals(30 * i, playback.seconds());
            assertEquals(Stage.GREEN, playback.signal().stage());
            assertEquals(playback.plan().intervals().get(i % 4), playback.signal().phase());
        }
    }

    @Test void skippingLeadsToTheSameTrafficAsWatching() {
        DemoPlayback skipped = mixed(8).playback(CycleMode.ADAPTIVE);
        for (int i = 0; i < 9; i++) {
            skipped.nextPhase();
            assertEquals(Stage.GREEN, skipped.signal().stage());
        }
        assertEquals(2, skipped.cycleIndex());
        DemoPlayback watched = mixed(8).playback(CycleMode.ADAPTIVE);
        watched.play();
        while (watched.nanos() < skipped.nanos())
            watched.advance(Math.min(FRAME, skipped.nanos() - watched.nanos()));
        watched.pause();
        assertSame(skipped, watched, "after nine phases");
    }

    @Test void aRestartGoesBackToTheFirstCycle() {
        DemoPlayback playback = mixed(4).playback(CycleMode.ADAPTIVE);
        playback.cycleSpeed();
        playback.play();
        playback.advance(130 * SECOND);
        assertTrue(playback.cycleIndex() > 0);
        List<Vehicle> later = playback.vehicles();
        playback.restart();
        assertEquals(2, playback.speed());
        assertSame(mixed(4).playback(CycleMode.ADAPTIVE), playback, "restarted");
        assertEquals(0, playback.cycleIndex());
        assertEquals(Optional.empty(), playback.previousCycle());
        playback.play();
        playback.advance(130 * SECOND);
        assertEquals(later, playback.vehicles());
    }

    @Test void theSeedDecidesAllPlans() {
        List<List<AdaptivePlan>> plans = new ArrayList<>();
        for (long seed : new long[] {11, 11, 12}) {
            var run = new ScenarioRuns(mixed(seed)).adaptive();
            List<AdaptivePlan> found = new ArrayList<>();
            while (run.cycleIndex() < 4) {
                found.add(run.adaptivePlan().orElseThrow());
                toNextCycle(run);
            }
            plans.add(found);
        }
        assertEquals(plans.get(0), plans.get(1));
        assertNotEquals(plans.get(0), plans.get(2));
    }

    @Test void aSingleCycleMeasuresNothing() {
        DemoPlayback playback = residential(NOBODY).playback();
        for (int i = 0; i < 5; i++) playback.nextPhase();
        assertEquals(State.COMPLETE, playback.state());
        assertEquals(0, playback.cycleIndex());
        assertEquals(playback.seconds(), playback.cycleSeconds());
        assertEquals(List.of(), playback.coverage());
        assertEquals(Optional.empty(), playback.adaptivePlan());
    }

    // Measuring

    /** A02, against samples that are kept and pooled by {@link SpeedSummary} itself. */
    @Test void theSensorsPoolEveryVehicleOnTheApproachOncePerSecond() {
        var run = new ScenarioRuns(mixed(3)).adaptive();
        List<PhaseLane> lanes = run.coverage().stream().map(LaneCoverage::lane).toList();
        for (int cycle = 0; cycle < 3; cycle++) {
            List<List<List<Double>>> samples = new ArrayList<>();
            lanes.forEach(lane -> samples.add(new ArrayList<>()));
            for (int step = 0; run.cycleIndex() == cycle; step++) {
                if (step % STEPS_PER_SECOND == 0) {
                    for (int i = 0; i < lanes.size(); i++) samples.get(i).add(speeds(run, lanes.get(i)));
                    assertEquals(step / STEPS_PER_SECOND + 1, run.coverage().getFirst().speed().expectedSamples());
                }
                run.advanceTo(run.nanos() + STEP_NANOS);
            }
            for (int i = 0; i < lanes.size(); i++) {
                SpeedSummary expected = SpeedSummary.from(samples.get(i).size(), samples.get(i));
                SpeedSummary actual = run.adaptivePlan().orElseThrow().lanes().get(i).speed().orElseThrow();
                assertEquals(expected.expectedSamples(), actual.expectedSamples());
                assertEquals(expected.validSamples(), actual.validSamples());
                assertEquals(expected.emptySamples(), actual.emptySamples());
                assertEquals(expected.vehicleObservations(), actual.vehicleObservations());
                assertEquals(expected.speed().orElse(-1), actual.speed().orElse(-1), 1e-9);
            }
        }
    }

    private static List<Double> speeds(ContinuousRun run, PhaseLane lane) {
        return run.traffic().cars().stream()
                .filter(car -> car.approach() == lane.approach() && car.lane() == lane.lane())
                .filter(car -> !car.pastStopLine() && lane.phase().serves(car.movement()))
                .map(car -> car.speed * 3.6).toList();
    }

    /** A02. */
    @Test void lostSamplesAreNotTakenForEmptyOnes() {
        var run = new ScenarioRuns(residential(NOBODY)).adaptive(cycle -> TimingConfig.DEFAULT,
                (cycle, second, lane) -> second % 10 != 0);
        toNextCycle(run);
        for (AdaptivePlan.Lane lane : run.adaptivePlan().orElseThrow().lanes()) {
            assertEquals(new SpeedSummary(OptionalDouble.empty(), 120, 108, 108, 0), lane.speed().orElseThrow());
            assertEquals(12, lane.speed().orElseThrow().dropouts());
        }
        assertEquals(ScoringMode.SPEED_DEFICIT, run.adaptivePlan().orElseThrow().mode(), "nobody waits");
    }

    /** A01 and A02. */
    @Test void aDeadSensorMakesTheWholeJunctionFallBackForOneCycle() {
        // All go straight on, so that whoever is first in a lane that waits can go in its phase.
        Demand straight = FLOOD;
        for (Approach approach : Approach.values())
            straight = straight.withArm(approach, arm -> arm.withTurns(Map.of(Turn.STRAIGHT, 100)));
        var run = new ScenarioRuns(residential(straight)).adaptive(cycle -> TimingConfig.DEFAULT,
                (cycle, second, lane) -> cycle > 0 || lane.approach() != Approach.EAST);
        assertEquals(List.of("no previous complete cycle"), run.adaptivePlan().orElseThrow().fallbackReasons());
        toNextCycle(run);
        AdaptivePlan plan = run.adaptivePlan().orElseThrow();
        assertEquals(ScoringMode.QUEUE_ONLY_FALLBACK, plan.mode());
        assertEquals(1, plan.fallbackReasons().size());
        assertTrue(plan.fallbackReasons().getFirst().startsWith("missing speed for EW thru, East lane 1 (queue "),
                plan.fallbackReasons().toString());
        plan.lanes().forEach(lane -> assertEquals(lane.queue(), lane.score()));
        assertTrue(plan.lanes().getFirst().speed().orElseThrow().speed().isPresent());
        toNextCycle(run);
        assertEquals(ScoringMode.SPEED_DEFICIT, run.adaptivePlan().orElseThrow().mode());
    }

    // T34 (A04)

    @Test void eachWindowIsTheWholeCycleBefore() {
        var run = new ScenarioRuns(residential(NOBODY)).adaptive(cycle -> cycle == 0
                ? new TimingConfig(90, 5, 15, 80) : TimingConfig.DEFAULT, Reception.IDEAL);
        assertEquals(90, run.plan().cycleSeconds(), 1e-9);
        for (int seconds : new int[] {90, 120}) {
            toNextCycle(run);
            assertEquals(seconds, run.previousCycle().orElseThrow().realizedSeconds());
            for (AdaptivePlan.Lane lane : run.adaptivePlan().orElseThrow().lanes())
                assertEquals(new SpeedSummary(OptionalDouble.empty(), seconds, seconds, seconds, 0),
                        lane.speed().orElseThrow());
        }
        assertEquals(210 * SECOND, run.nanos());
    }

    @Test void aHoldAtTheVeryEndBelongsToTheWindow() {
        var run = new ScenarioRuns(residential(onlyNorthStraight(1))).adaptive();
        ScenarioCar car = run.traffic().cars().getFirst();
        double stopLine = car.path.stopLinePosition();
        run.traffic().blockExit(Approach.SOUTH, stopLine + 3); // it can never leave
        run.advanceTo(119 * SECOND);
        assertEquals(0, car.speed);
        car.place(stopLine + 1, 0); // as if it had entered and got stuck
        car.going = true;
        long end = 7822; // steps, which are 122.21875 s
        run.advanceTo((end - 1) * STEP_NANOS);
        assertTrue(run.holding());
        assertEquals(0, run.cycleIndex());
        car.cleared = true;
        run.advanceTo(end * STEP_NANOS);
        assertEquals(1, run.cycleIndex());
        assertEquals(122.21875, run.previousCycle().orElseThrow().realizedSeconds());
        assertEquals(List.of(0.0, 0.0, 0.0, 0.0), run.overruns(), "those of the new cycle");

        AdaptivePlan.Lane north = run.adaptivePlan().orElseThrow().lanes().getFirst();
        assertEquals("NS thru, North lane 1", north.lane().label());
        // Seen standing at 0 to 119 s, and past the stop line at 120, 121 and 122 s.
        assertEquals(new SpeedSummary(OptionalDouble.of(0), 123, 123, 3, 120), north.speed().orElseThrow());
        assertEquals(0, north.queue());
    }

    @Test void queuesAreReadAsEachCycleBeginsAndWindowsCoverHolds() {
        // Too slow to cross this wide junction during a clearance.
        var run = new ScenarioRuns(ScenarioDraft.of(RoadPreset.DEDICATED_TURNS.layout()).withDemand(FLOOD)
                .withVehicles(new VehicleMix(Map.of(VehicleType.BICYCLE, 100))).build()).adaptive();
        boolean fractional = false;
        for (int cycle = 0; cycle < 4; cycle++) {
            AdaptivePlan plan = run.adaptivePlan().orElseThrow();
            assertEquals(plan.plan(), run.plan());
            for (AdaptivePlan.Lane lane : plan.lanes())
                assertEquals(run.traffic().queue(lane.lane()), new LaneQueue(lane.queueOnRoad(), lane.queueOutside()));
            assertEquals(List.of(1), run.coverage().stream()
                    .map(lane -> lane.speed().expectedSamples()).distinct().toList(), "the next window has begun");
            run.advanceTo(run.nanos() + 50 * SECOND);
            assertTrue(plan == run.adaptivePlan().orElseThrow(), "it stays for the whole cycle");
            toNextCycle(run);
            double realized = run.previousCycle().orElseThrow().realizedSeconds();
            fractional |= realized != Math.rint(realized);
            for (AdaptivePlan.Lane lane : run.adaptivePlan().orElseThrow().lanes())
                assertEquals(Math.ceil(realized), lane.speed().orElseThrow().expectedSamples());
        }
        assertTrue(fractional, "no clearance was held for part of a second");
    }

    // Queues

    private static LaneQueue northQueue(ContinuousRun run) {
        return run.traffic().queue(run.coverage().getFirst().lane());
    }

    @Test void aQueueEndsAtTheFirstWhoMovesOrLeavesAGap() {
        var run = new ScenarioRuns(residential(onlyNorthStraight(5))).adaptive();
        List<ScenarioCar> cars = run.traffic().cars();
        assertEquals(new LaneQueue(5, 0), northQueue(run), "those who wait at the start count at once");
        cars.get(2).slowSteps = 2 * STEPS_PER_SECOND - 1;
        assertEquals(new LaneQueue(2, 0), northQueue(run));
        cars.get(2).slowSteps++;
        assertEquals(new LaneQueue(5, 0), northQueue(run));

        cars.get(4).front = cars.get(3).rear() - 7.9;
        assertEquals(new LaneQueue(5, 0), northQueue(run));
        cars.get(4).front = cars.get(3).rear() - 8.1;
        assertEquals(new LaneQueue(4, 0), northQueue(run));
        cars.getFirst().front = cars.getFirst().path.stopLinePosition() - 8.1;
        assertEquals(new LaneQueue(0, 0), northQueue(run), "nobody waits at the line");
    }

    @Test void slownessHasToLastWithoutABreak() {
        ScenarioCar car = new ScenarioRuns(residential(onlyNorthStraight(1))).adaptive().traffic().cars().getFirst();
        car.speed = 5.1 / 3.6;
        car.timeQueueing();
        assertFalse(car.queued());
        car.speed = 4.9 / 3.6;
        for (int i = 1; i < 2 * STEPS_PER_SECOND; i++) car.timeQueueing();
        assertFalse(car.queued());
        car.timeQueueing();
        assertTrue(car.queued());
    }

    @Test void aQueueEndsAtABlockedExit() {
        var run = new ScenarioRuns(residential(onlyNorthStraight(5))).adaptive();
        run.traffic().blockExit(Approach.SOUTH, 0);
        assertEquals(new LaneQueue(0, 0), northQueue(run));
        run.traffic().openExit(Approach.SOUTH);
        assertEquals(new LaneQueue(5, 0), northQueue(run));
    }

    @Test void theBacklogCountsOnlyWhileTheQueueReachesIt() {
        var run = new ScenarioRuns(residential(onlyNorthStraight(ArmDemand.MAX_QUEUE))).adaptive();
        List<ScenarioCar> cars = run.traffic().cars();
        int outside = run.waitingOutside();
        assertTrue(outside > 0);
        assertEquals(new LaneQueue(ArmDemand.MAX_QUEUE - outside, outside), northQueue(run));
        long observed = run.coverage().getFirst().speed().vehicleObservations();
        assertEquals(cars.size(), observed, "the sensors do not see them");
        cars.getLast().slowSteps = 0;
        assertEquals(new LaneQueue(cars.size() - 1, 0), northQueue(run));
    }

    @Test void whoeverArrivesOutsideCountsOnlyAfterTwoSeconds() {
        RoadScenario scenario = residential(NOBODY.withArm(Approach.NORTH, arm -> new ArmDemand(
                ArmDemand.MAX_QUEUE, ArmDemand.MAX_RATE, ArmDemand.MAX_RATE, Map.of(Turn.STRAIGHT, 100))));
        var run = new ScenarioRuns(scenario).adaptive();
        List<Double> arrivals = new ScenarioRuns(scenario).schedule().trips().stream()
                .filter(trip -> !trip.waitsAtStart()).map(Trip::arrival).toList();
        int seeded = run.waitingOutside();
        int onRoad = ArmDemand.MAX_QUEUE - seeded;
        boolean someTooNew = false;
        for (int step = 1; step <= 10 * STEPS_PER_SECOND; step++) {
            run.traffic().blockExit(Approach.SOUTH, 0); // so that nobody moves on
            run.advanceTo(step * STEP_NANOS);
            run.traffic().openExit(Approach.SOUTH);
            double now = step * STEP;
            int longEnough = (int) arrivals.stream().filter(arrival -> now - arrival >= 2).count();
            int arrived = (int) arrivals.stream().filter(arrival -> arrival <= now - STEP).count();
            assertEquals(new LaneQueue(onRoad, seeded + longEnough), northQueue(run), "at " + now);
            assertEquals(seeded + arrived, run.waitingOutside(), "everyone at " + now);
            someTooNew |= longEnough < arrived;
        }
        assertTrue(someTooNew);
        assertTrue(northQueue(run).outside() > seeded);
    }

    @Test void aSharedLaneCountsForOnePhaseAtATime() {
        for (long seed = 0; seed < 10; seed++) {
            Demand demand = NOBODY.withSeed(seed).withArm(Approach.NORTH,
                    arm -> new ArmDemand(12, 0, 0, Map.of(Turn.LEFT, 50, Turn.STRAIGHT, 50)));
            var run = new ScenarioRuns(residential(demand)).adaptive();
            List<ScenarioCar> cars = run.traffic().cars();
            Turn first = cars.getFirst().movement().turn();
            long leading = cars.stream().takeWhile(car -> car.movement().turn() == first).count();
            for (AdaptivePlan.Lane lane : run.adaptivePlan().orElseThrow().lanes())
                assertEquals(lane.lane().approach() == Approach.NORTH
                        && lane.lane().phase().serves(cars.getFirst().movement()) ? leading : 0, lane.queue());
        }
    }
}
