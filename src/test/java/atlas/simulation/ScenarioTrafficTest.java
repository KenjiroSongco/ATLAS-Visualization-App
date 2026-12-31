package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.DemandSchedule.Trip;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.SignalStatus.Stage;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Whole runs of applied roads, checked step by step. */
class ScenarioTrafficTest {
    private static final double STEP = ApproachTraffic.STEP;
    private static final long STEP_NANOS = JunctionRun.STEP_NANOS;
    private static final long SECOND = TrafficSimulation.NANOS_PER_SECOND;
    /** No run may take longer, which would mean that the signals wait for someone who never leaves. */
    private static final int MOST_STEPS = 300 * TrafficSimulation.STEPS_PER_SECOND;

    private interface Check {
        void after(SignalStatus signalDuringStep, int step, String what);
    }

    /** With as many types as fit the preset. */
    private static RoadScenario mixed(RoadPreset preset, long seed) {
        VehiclePreset vehicles = preset == RoadPreset.MAJOR_INTERSECTION
                ? VehiclePreset.ALL_TYPES : VehiclePreset.CITY_STREETS;
        return ScenarioDraft.of(preset.layout()).withVehicles(vehicles.mix())
                .withDemand(Demand.USUAL.withSeed(seed)).build();
    }

    private static ArmDemand queue(int waiting, Turn turn) {
        return new ArmDemand(waiting, 0, 0, Map.of(turn, 100));
    }

    private static JunctionRun<ScenarioTraffic> run(RoadScenario scenario) {
        return new ScenarioRuns(scenario).get();
    }

    /** Takes one step at a time to the end. */
    private static void play(JunctionRun<ScenarioTraffic> run, String name, Check check) {
        for (int step = 1; !run.complete(); step++) {
            assertTrue(step < MOST_STEPS, name + " does not end");
            SignalStatus signal = run.signal();
            run.advanceTo(step * STEP_NANOS);
            check.after(signal, step, name + " at " + step * STEP + ": ");
        }
    }

    private static double dot(double x, double y, Point axis) {
        return x * axis.x() + y * axis.y();
    }

    /** Whether the outlines of two vehicles overlap, tried along the sides of both. */
    private static boolean overlap(Vehicle a, Vehicle b) {
        double dx = b.centre().x() - a.centre().x();
        double dy = b.centre().y() - a.centre().y();
        double reach = (a.length() + b.length() + a.width() + b.width()) / 2;
        if (Math.abs(dx) > reach || Math.abs(dy) > reach) return false;
        for (Point ahead : List.of(a.heading(), b.heading()))
            for (Point axis : List.of(ahead, new Point(-ahead.y(), ahead.x())))
                if (Math.abs(dot(dx, dy, axis)) >= reach(a, axis) + reach(b, axis)) return false;
        return true;
    }

    private static double reach(Vehicle vehicle, Point axis) {
        Point heading = vehicle.heading();
        return vehicle.length() / 2 * Math.abs(dot(heading.x(), heading.y(), axis))
                + vehicle.width() / 2 * Math.abs(dot(-heading.y(), heading.x(), axis));
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void vehiclesOfAllTypesNeverTouchJumpOrTurnAbruptly(RoadPreset preset) {
        var run = run(mixed(preset, 3));
        Map<Integer, Vehicle> before = new HashMap<>();
        Set<VehicleType> seen = EnumSet.noneOf(VehicleType.class);
        play(run, preset.title(), (signal, step, what) -> {
            List<Vehicle> vehicles = run.vehicles();
            for (int i = 0; i < vehicles.size(); i++) {
                Vehicle vehicle = vehicles.get(i);
                seen.add(vehicle.type());
                if (step % 4 == 0)
                    for (int j = i + 1; j < vehicles.size(); j++) {
                        Vehicle other = vehicles.get(j);
                        assertFalse(overlap(vehicle, other), () -> what + vehicle + " touches " + other);
                    }
                Vehicle earlier = before.put(vehicle.id(), vehicle);
                if (earlier == null) continue;
                assertTrue(vehicle.front() >= earlier.front(), () -> what + vehicle + " goes backwards");
                assertTrue(Math.hypot(vehicle.centre().x() - earlier.centre().x(),
                        vehicle.centre().y() - earlier.centre().y()) < 0.3, () -> what + vehicle + " jumps");
                assertTrue(Math.hypot(vehicle.heading().x() - earlier.heading().x(),
                        vehicle.heading().y() - earlier.heading().y()) < 0.05, () -> what + vehicle + " spins");
                assertTrue(earlier.speed() < 1 || earlier.speed() - vehicle.speed() < 6 * STEP,
                        () -> what + vehicle + " brakes too hard from " + earlier.speed());
            }
        });
        assertTrue(seen.size() > 3, preset + " only had " + seen);
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void vehiclesEnterOnTheirOwnGreenAndOnlyWithTheirPhase(RoadPreset preset) {
        RoadScenario scenario = mixed(preset, 8);
        var run = run(scenario);
        Set<Integer> entered = new HashSet<>();
        play(run, preset.title(), (signal, step, what) -> {
            for (ScenarioCar car : run.traffic().cars()) {
                if (!car.pastStopLine()) continue;
                if (!car.cleared)
                    assertTrue(run.complete() || run.signal().served().contains(car.movement())
                            || signal.served().contains(car.movement()), () -> what + car.movement() + " is left over");
                if (!entered.add(car.id)) continue;
                assertTrue(car.going, () -> what + car.id + " was not committed");
                for (SignalStatus status : List.of(signal, run.signal()))
                    assertEquals(SignalAspect.GREEN, status.aspect(car.approach(), car.movement().turn()),
                            () -> what + car.movement() + " enters without green");
            }
        });
        assertTrue(entered.size() > 10, preset + " let only " + entered.size() + " in");
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void thePlanStaysAndOverrunsOnlyLastUntilTheJunctionIsClear(RoadPreset preset) {
        var run = run(mixed(preset, 5));
        var plan = run.plan();
        Map<PhaseInterval, Integer> greenSteps = new HashMap<>();
        play(run, preset.title(), (signal, step, what) -> {
            if (signal.stage() == Stage.GREEN) greenSteps.merge(signal.phase(), 1, Integer::sum);
            if (run.holding()) assertFalse(run.traffic().junctionClear(), () -> what + "held for nobody");
            double overrun = run.overruns().stream().mapToDouble(Double::doubleValue).sum();
            assertEquals(step * STEP, run.planSeconds() + overrun, 1e-6, () -> what + "plan and overrun");
        });
        assertSame(plan, run.plan());
        assertEquals(120, plan.cycleSeconds(), 1e-6);
        for (PhaseInterval phase : plan.intervals())
            assertEquals(phase.greenSeconds(), greenSteps.get(phase) * STEP, 2 * STEP, phase.label());
    }

    @Test void nobodyIsLostWhileApproachesAreFull() {
        Demand flood = Demand.USUAL;
        for (Approach approach : Approach.values())
            flood = flood.withArm(approach, arm -> arm.withQueue(ArmDemand.MAX_QUEUE)
                    .withRates(ArmDemand.MAX_RATE, ArmDemand.MAX_RATE));
        RoadScenario scenario = ScenarioDraft.of(RoadPreset.RESIDENTIAL.layout())
                .withScheme(PhaseScheme.SEQUENTIAL).withDemand(flood).build();
        var runs = new ScenarioRuns(scenario);
        var run = runs.get();
        int all = Approach.values().length * ArmDemand.MAX_QUEUE;
        Set<Integer> seen = new HashSet<>(run.vehicles().stream().map(Vehicle::id).toList());
        int fitted = seen.size();
        assertTrue(fitted < all && fitted > 40, fitted + " fit on the road");
        assertEquals(all - fitted, run.waitingOutside());

        Map<Approach, Integer> latest = new HashMap<>();
        play(run, "flood", (signal, step, what) -> {
            for (Vehicle vehicle : run.vehicles()) {
                if (!seen.add(vehicle.id())) continue;
                Integer before = latest.put(vehicle.approach(), vehicle.id());
                assertTrue(before == null || before < vehicle.id(), () -> what + vehicle.id() + " pushed in");
            }
            if (step % TrafficSimulation.STEPS_PER_SECOND != 0) return;
            double now = (step - 1) * STEP;
            long due = runs.schedule().trips().stream().filter(trip -> trip.arrival() <= now).count();
            assertEquals(due, seen.size() + run.waitingOutside(), () -> what + "somebody is missing");
        });
        assertTrue(seen.size() > fitted, "those outside move up");
        assertTrue(run.waitingOutside() > 0, "far more came than could go");
    }

    @Test void eachRunOfAScenarioIsTheSame() {
        var runs = new ScenarioRuns(mixed(RoadPreset.ASYMMETRIC, 21));
        var first = runs.get();
        var second = runs.get();
        first.advanceTo(45 * SECOND);
        for (long time = 0; time <= 45 * SECOND; time += 7_300_001) second.advanceTo(time);
        second.advanceTo(45 * SECOND);
        assertEquals(first.vehicles(), second.vehicles(), "whatever the frame rate");
        assertEquals(first.signal(), second.signal());
    }

    @Test void aPlaybackRepeatsItselfAfterARestart() {
        DemoPlayback playback = mixed(RoadPreset.DEDICATED_TURNS, 4).playback();
        assertEquals(State.PAUSED, playback.state());
        List<Vehicle> start = playback.vehicles();
        assertFalse(start.isEmpty());
        for (int i = 0; i < 30; i++) playback.stepSecond();
        List<Vehicle> later = playback.vehicles();
        assertNotEquals(start, later);

        playback.restart();
        assertEquals(start, playback.vehicles());
        for (int i = 0; i < 30; i++) playback.stepSecond();
        assertEquals(later, playback.vehicles());

        for (int i = 0; i < 4 && playback.state() != State.COMPLETE; i++) playback.nextPhase();
        assertEquals(State.COMPLETE, playback.state(), "after all four phases");
        assertEquals(120, playback.planSeconds(), 1e-6);
    }

    @Test void theScoresCountThoseWhoCouldGoInTheInitialQueue() {
        Demand demand = Demand.USUAL.withSurge(new Surge(0, 1, 0))
                .withArm(Approach.NORTH, arm -> queue(5, Turn.LEFT))
                .withArm(Approach.SOUTH, arm -> queue(3, Turn.STRAIGHT))
                .withArm(Approach.EAST, arm -> queue(0, Turn.STRAIGHT))
                .withArm(Approach.WEST, arm -> queue(0, Turn.STRAIGHT));
        var plan = run(ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withDemand(demand).build()).plan();
        assertEquals(List.of(3.0, 5.0, 0.0, 0.0), plan.intervals().stream().map(PhaseInterval::score).toList());
        assertEquals(List.of("NS thru", "NS left", "EW thru", "EW left"),
                plan.intervals().stream().map(PhaseInterval::label).toList());
    }

    @Test void aSharedLaneCountsOnlyUpToTheFirstWhoCannotGo() {
        Demand demand = Demand.USUAL;
        for (Approach approach : Approach.values())
            demand = demand.withArm(approach, arm -> approach == Approach.NORTH
                    ? new ArmDemand(12, 0, 0, Map.of(Turn.LEFT, 50, Turn.STRAIGHT, 50)) : queue(0, Turn.STRAIGHT));
        for (long seed = 0; seed < 10; seed++) {
            var runs = new ScenarioRuns(ScenarioDraft.of(RoadPreset.RESIDENTIAL.layout())
                    .withDemand(demand.withSeed(seed)).build());
            List<Trip> queue = runs.schedule().trips();
            Turn first = queue.getFirst().movement().turn();
            long leading = queue.stream().takeWhile(trip -> trip.movement().turn() == first).count();
            List<Double> scores = runs.get().plan().intervals().stream().map(PhaseInterval::score).toList();
            assertEquals(first == Turn.LEFT ? 0.0 : leading, scores.get(0), "seed " + seed);
            assertEquals(first == Turn.LEFT ? leading : 0.0, scores.get(1), "seed " + seed);
        }
    }

    @Test void nobodyEntersWithoutRoomBeyondTheJunction() {
        RoadLayout road = RoadPreset.STANDARD_URBAN.layout();
        Demand demand = Demand.USUAL.withArm(Approach.NORTH, arm -> queue(6, Turn.STRAIGHT));
        var run = run(ScenarioDraft.of(road).withDemand(demand).build());
        double edge = new RoadGeometry(road).arm(Approach.SOUTH).crosswalkNear();
        run.traffic().blockExit(Approach.SOUTH, edge + 3);
        run.advanceTo(8 * SECOND);
        assertTrue(run.traffic().cars().stream().noneMatch(car ->
                car.approach() == Approach.NORTH && car.pastStopLine()), "their exit is full");
        assertTrue(run.traffic().cars().stream().anyMatch(car ->
                car.approach() == Approach.SOUTH && car.pastStopLine()), "the others go");
        run.traffic().openExit(Approach.SOUTH);
        run.advanceTo(13 * SECOND);
        assertTrue(run.traffic().cars().stream().anyMatch(car ->
                car.approach() == Approach.NORTH && car.pastStopLine()), "now there is room");
    }

    @Test void plansOfTwoAndSixPhasesArePlayedToTheEnd() {
        RoadLayout noLefts = RoadPreset.STANDARD_URBAN.layout();
        for (Approach arm : Approach.values())
            noLefts = noLefts.withLaneUse(arm, 0, noLefts.arm(arm).inbound().getFirst().without(Turn.LEFT));
        ScenarioDraft two = ScenarioDraft.of(noLefts);
        ScenarioDraft six = ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withScheme(PhaseScheme.CUSTOM)
                .withCustomPhases(6)
                .withPhase(new atlas.road.Movement(Approach.EAST, Turn.LEFT), 4)
                .withPhase(new atlas.road.Movement(Approach.SOUTH, Turn.LEFT), 5);
        for (ScenarioDraft draft : List.of(two, six)) {
            int phases = draft == two ? 2 : 6;
            DemoPlayback playback = draft.build().playback();
            assertEquals(phases, playback.plan().intervals().size());
            for (int i = 0; i < phases; i++) {
                assertEquals(playback.plan().intervals().get(i), playback.signal().phase());
                playback.nextPhase();
            }
            assertEquals(State.COMPLETE, playback.state());
            assertEquals(phases, playback.overruns().size());
        }
    }
}
