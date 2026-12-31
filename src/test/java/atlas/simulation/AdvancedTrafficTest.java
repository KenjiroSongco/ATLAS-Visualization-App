package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.Point;
import atlas.road.Turn;
import atlas.simulation.SignalStatus.Stage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Checks the acceptance criteria M5.5-A01 to A04 on whole runs, step by step and for many seeds. */
class AdvancedTrafficTest {
    private static final double STEP = ApproachTraffic.STEP;
    private static final double STOP_LINE = -AdvancedDemo.GEOMETRY.stopLineDistance();
    private static final double JUNCTION_EDGE = AdvancedDemo.GEOMETRY.crosswalkNear();
    /** No run may take longer, which would mean that the signals wait for a car that never leaves. */
    private static final int MOST_STEPS = 200 * TrafficSimulation.STEPS_PER_SECOND;

    /** Includes 55, which the demonstration uses. */
    static LongStream seeds() {
        return LongStream.concat(LongStream.range(0, 15), LongStream.of(55));
    }

    private interface Check {
        void after(AdvancedRun run, SignalStatus signalDuringStep, String what);
    }

    /** Takes one step at a time to the end. */
    private static void play(AdvancedRun run, long seed, Check check) {
        for (int step = 1; !run.complete(); step++) {
            assertTrue(step < MOST_STEPS, "seed " + seed + " does not end");
            SignalStatus signal = run.signal();
            run.advanceTo(step * AdvancedRun.STEP_NANOS);
            check.after(run, signal, "seed " + seed + " at " + step * STEP + ": ");
        }
    }

    private static boolean inJunction(AdvancedCar car) {
        return car.going && car.front > STOP_LINE && car.exitRear() < JUNCTION_EDGE;
    }

    private static double dot(double x, double y, Point axis) {
        return x * axis.x() + y * axis.y();
    }

    /** Whether the outlines of two cars overlap, tried along the sides of both. */
    private static boolean overlap(Vehicle a, Vehicle b) {
        double dx = b.centre().x() - a.centre().x();
        double dy = b.centre().y() - a.centre().y();
        if (Math.hypot(dx, dy) > 6) return false;
        for (Point ahead : List.of(a.heading(), b.heading()))
            for (Point axis : List.of(ahead, new Point(-ahead.y(), ahead.x())))
                if (Math.abs(dot(dx, dy, axis)) >= reach(a, axis) + reach(b, axis)) return false;
        return true;
    }

    private static double reach(Vehicle car, Point axis) {
        Point heading = car.heading();
        return car.length() / 2 * Math.abs(dot(heading.x(), heading.y(), axis))
                + car.width() / 2 * Math.abs(dot(-heading.y(), heading.x(), axis));
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void carsNeverTouchJumpOrTurnAbruptly(long seed) {
        Map<Integer, Vehicle> before = new HashMap<>();
        play(AdvancedDemo.run(seed), seed, (run, signal, what) -> {
            List<Vehicle> cars = run.vehicles();
            for (int i = 0; i < cars.size(); i++) {
                Vehicle car = cars.get(i);
                for (int j = i + 1; j < cars.size(); j++)
                    assertFalse(overlap(car, cars.get(j)), () -> what + car + " touches another car");
                Vehicle earlier = before.put(car.id(), car);
                if (earlier == null) continue;
                assertTrue(car.front() >= earlier.front(), () -> what + car + " goes backwards");
                assertTrue(Math.hypot(car.centre().x() - earlier.centre().x(),
                        car.centre().y() - earlier.centre().y()) < 0.2, () -> what + car + " jumps");
                assertTrue(Math.hypot(car.heading().x() - earlier.heading().x(),
                        car.heading().y() - earlier.heading().y()) < 0.03, () -> what + car + " spins");
            }
        });
    }

    /** A03: opposing traffic uses the junction at once, and conflicting traffic never does. */
    @ParameterizedTest
    @MethodSource("seeds")
    void compatibleFlowsShareTheJunctionAndConflictingOnesNever(long seed) {
        boolean[] opposing = {false};
        play(AdvancedDemo.run(seed), seed, (run, signal, what) -> {
            List<AdvancedCar> inside = run.traffic().cars().stream()
                    .filter(AdvancedTrafficTest::inJunction).toList();
            for (AdvancedCar a : inside)
                for (AdvancedCar b : inside) {
                    assertTrue(a.movement().compatibleWith(b.movement()),
                            () -> what + a.movement() + " meets " + b.movement());
                    opposing[0] |= a.approach != b.approach;
                }
        });
        assertTrue(opposing[0], "seed " + seed + ": opposing traffic at the same time");
    }

    /** A02: cars enter on their own signal, from a lane that allows it. */
    @ParameterizedTest
    @MethodSource("seeds")
    void carsEnterOnlyWithPermissionAndAllTurnsAreMade(long seed) {
        Set<Integer> entered = new HashSet<>();
        Set<Turn> made = EnumSet.noneOf(Turn.class);
        Set<Set<Turn>> perLane = new HashSet<>();
        Map<List<Object>, Set<Turn>> turnsByLane = new HashMap<>();
        play(AdvancedDemo.run(seed), seed, (run, signal, what) -> {
            for (AdvancedCar car : run.traffic().cars()) {
                if (car.front <= STOP_LINE || !entered.add(car.id)) continue;
                assertTrue(car.going, () -> what + car.id + " was not committed");
                assertFalse(car.inWrongLane() || car.changingLane(), () -> what + car.id + " is in the wrong lane");
                assertEquals(SignalAspect.GREEN, signal.aspect(car.approach, car.turn()),
                        () -> what + car.movement() + " enters without green");
                assertEquals(SignalAspect.GREEN, run.signal().aspect(car.approach, car.turn()),
                        () -> what + car.movement() + " has only just entered, but green is over");
                made.add(car.turn());
                turnsByLane.computeIfAbsent(List.of(car.approach, car.lane()),
                        lane -> EnumSet.noneOf(Turn.class)).add(car.turn());
            }
        });
        perLane.addAll(turnsByLane.values());
        assertEquals(EnumSet.allOf(Turn.class), made, "seed " + seed);
        assertTrue(perLane.contains(EnumSet.of(Turn.STRAIGHT, Turn.RIGHT)), "seed " + seed + " shares a lane");
    }

    /** A02: lane changes happen where they can be seen, with room in front and behind. */
    @ParameterizedTest
    @MethodSource("seeds")
    void carsChangeLaneSafelyAndInView(long seed) {
        Set<Integer> changing = new HashSet<>();
        Set<Integer> finished = new HashSet<>();
        boolean[] inView = {false};
        play(AdvancedDemo.run(seed), seed, (run, signal, what) -> {
            List<AdvancedCar> cars = run.traffic().cars();
            for (AdvancedCar car : cars) {
                if (!car.changingLane()) {
                    if (changing.remove(car.id)) finished.add(car.id);
                    continue;
                }
                assertTrue(car.front < STOP_LINE, () -> what + car.id + " changes lane in the junction");
                Vehicle seen = car.vehicle(1);
                double offset = Math.abs(car.approach.outward().x() == 0 ? seen.centre().x() : seen.centre().y());
                assertTrue(offset > 1.7 && offset < 5.3, () -> what + car.id + " leaves its two lanes");
                inView[0] |= offset > 2.5 && offset < 4.5
                        && Math.abs(seen.centre().x()) < 50 && Math.abs(seen.centre().y()) < 30;
                if (!changing.add(car.id)) continue;
                for (AdvancedCar other : cars) {
                    if (other == car || other.approach != car.approach || other.cleared
                            || other.lane() != car.lane()) continue;
                    double gap = other.front > car.front ? other.rear() - car.front : car.rear() - other.front;
                    assertTrue(gap > 1.7, () -> what + car.id + " cuts in with " + gap + " m");
                }
            }
        });
        assertFalse(finished.isEmpty(), "seed " + seed + " has no lane change");
        assertTrue(inView[0], "seed " + seed + " has no lane change in view");
    }

    /** A04: the slow car makes the first clearance last longer. The plan and the greens stay as they are. */
    @ParameterizedTest
    @MethodSource("seeds")
    void aSlowCarExtendsTheClearanceButNotThePlan(long seed) {
        AdvancedRun run = AdvancedDemo.run(seed);
        var plan = run.plan();
        Map<PhaseInterval, Integer> greenSteps = new HashMap<>();
        boolean[] slowCarHeldIt = {false};
        play(run, seed, (now, signal, what) -> {
            if (signal.stage() == Stage.GREEN) greenSteps.merge(signal.phase(), 1, Integer::sum);
            double real = (double) now.nanos() / TrafficSimulation.NANOS_PER_SECOND;
            double overrun = now.overruns().stream().mapToDouble(Double::doubleValue).sum();
            assertEquals(real, now.planSeconds() + overrun, 1e-6, what + "plan and overrun make up the time");
            if (!now.holding()) return;
            assertEquals(Stage.ALL_RED, now.signal().stage(), what);
            assertEquals(0, now.signal().remainingSeconds(), 1e-6, what);
            List<AdvancedCar> left = now.traffic().cars().stream().filter(car -> car.going && !car.cleared).toList();
            assertFalse(left.isEmpty(), what + "held for nobody");
            slowCarHeldIt[0] |= left.stream().anyMatch(car -> car.topSpeed < 4);
        });
        assertTrue(slowCarHeldIt[0], "seed " + seed);
        assertTrue(run.overruns().getFirst() > 1, "seed " + seed + " " + run.overruns());
        assertSame(plan, run.plan());
        assertEquals(120, run.planSeconds(), 1e-6);
        for (PhaseInterval phase : plan.intervals())
            assertEquals(phase.greenSeconds(), greenSteps.get(phase) * STEP, 2 * STEP, "seed " + seed + " " + phase);
    }

    /** The same at times that fall between two steps, as the frames on screen do. */
    @ParameterizedTest
    @MethodSource("seeds")
    void framesBetweenStepsShowSteadyTimesAndTheRightSignals(long seed) {
        AdvancedRun run = AdvancedDemo.run(seed);
        Map<Integer, Double> fronts = new HashMap<>();
        double plan = 0;
        List<Double> overruns = run.overruns();
        boolean wasHolding = false;
        int framesHeld = 0;
        SignalStatus before = run.signal();
        long frame = 5_300_007; // a little over a third of a step, and never in time with the steps
        for (long time = frame; !run.complete(); time += frame) {
            assertTrue(time < MOST_STEPS * AdvancedRun.STEP_NANOS, "seed " + seed + " does not end");
            run.advanceTo(time);
            String what = "seed " + seed + " at " + time + " ns: ";
            SignalStatus signal = run.signal();

            assertTrue(run.planSeconds() >= plan, () -> what + "the plan goes back");
            if (wasHolding && run.holding()) {
                framesHeld++;
                assertEquals(plan, run.planSeconds(), what + "the plan moves during a hold");
            }
            double overrun = 0;
            for (int i = 0; i < overruns.size(); i++) {
                assertTrue(run.overruns().get(i) >= overruns.get(i), what + "an overrun shrinks");
                overrun += run.overruns().get(i);
            }
            assertEquals((double) run.nanos() / TrafficSimulation.NANOS_PER_SECOND,
                    run.planSeconds() + overrun, 1e-6, what + "plan and overrun make up the time");

            List<AdvancedCar> cars = run.traffic().cars();
            List<Vehicle> seen = run.vehicles();
            for (int i = 0; i < seen.size(); i++) {
                AdvancedCar car = cars.get(i);
                double front = seen.get(i).front();
                Double earlier = fronts.put(car.id, front);
                if (earlier != null && earlier <= STOP_LINE && front > STOP_LINE)
                    for (SignalStatus shown : List.of(before, signal))
                        assertEquals(SignalAspect.GREEN, shown.aspect(car.approach, car.turn()),
                                () -> what + car.movement() + " enters without green");
                if (signal.stage() == Stage.GREEN && car.going && !signal.served().contains(car.movement()))
                    assertTrue(car.path().exitDistance(front - car.length) >= JUNCTION_EDGE - 1e-9,
                            () -> what + "green before " + car.movement() + " is clear");
            }
            plan = run.planSeconds();
            overruns = run.overruns();
            wasHolding = run.holding();
            before = signal;
        }
        assertTrue(framesHeld > 100, "seed " + seed + ": frames during a hold: " + framesHeld);
    }

    private static AdvancedCar car(int id, int lane, Turn turn, double front, double topSpeed, double speed) {
        var car = new AdvancedCar(id, 0, new Random(id), topSpeed, topSpeed,
                AdvancedDemo.GEOMETRY, Approach.NORTH, lane, turn, front);
        car.place(front, speed);
        return car;
    }

    /** Signals for straight on and right from the north, whatever the stage. */
    private static SignalStatus signal(Stage stage, double remaining) {
        return new SignalStatus(stage, null, null, List.of(new Movement(Approach.NORTH, Turn.STRAIGHT),
                new Movement(Approach.NORTH, Turn.RIGHT)), 0, remaining);
    }

    private static void assertNobodyTouches(AdvancedTraffic traffic, String what) {
        List<Vehicle> cars = traffic.vehicles(1);
        for (int i = 0; i < cars.size(); i++)
            for (int j = i + 1; j < cars.size(); j++)
                assertFalse(overlap(cars.get(i), cars.get(j)), what + cars);
    }

    /** Regression: once out of its lane's list, a car took everyone left in it for a leader, and stopped. */
    @Test void aClearedCarDrivesOffWhateverWaitsBehindIt() {
        AdvancedCar leaving = car(0, 0, Turn.STRAIGHT, STOP_LINE - 1, 10, 0);
        AdvancedCar waiting = car(1, 0, Turn.LEFT, STOP_LINE - 8, 10, 0);
        var traffic = new AdvancedTraffic(AdvancedDemo.GEOMETRY, List.of(leaving, waiting));
        boolean cleared = false;
        for (int step = 0; traffic.cars().contains(leaving); step++) {
            assertTrue(step * STEP < 40, "still there at " + leaving.exitRear());
            double speed = leaving.speed;
            traffic.step(step * STEP, signal(Stage.GREEN, 100));
            if (cleared) assertTrue(leaving.speed >= speed, "slows down at " + leaving.exitRear());
            cleared = leaving.cleared;
        }
        assertTrue(leaving.exitRear() > ApproachTraffic.EXIT);
        assertEquals(List.of(waiting), traffic.cars());
        assertFalse(waiting.going, "its turn is not served");
        assertEquals(0, waiting.speed);
        assertTrue(waiting.front <= STOP_LINE && waiting.front > STOP_LINE - 2, "it has moved up");
    }

    @Test void aClearedCarStillFollowsTheOneAheadOnItsExit() {
        AdvancedCar slow = car(0, 0, Turn.STRAIGHT, STOP_LINE - 1, 3.6, 0);
        AdvancedCar fast = car(1, 0, Turn.STRAIGHT, STOP_LINE - 8, 11, 0);
        var traffic = new AdvancedTraffic(AdvancedDemo.GEOMETRY, List.of(slow, fast));
        boolean followed = false;
        for (int step = 0; !traffic.cars().isEmpty(); step++) {
            assertTrue(step * STEP < 90, "still there: " + traffic.vehicles(1));
            traffic.step(step * STEP, signal(Stage.GREEN, 100));
            if (!traffic.cars().contains(slow)) continue;
            assertTrue(slow.exitRear() - fast.exitFront() > ApproachTraffic.STANDING_GAP - 0.1);
            followed |= slow.cleared && fast.cleared;
        }
        assertTrue(followed);
    }

    @Test void aSharedLaneFlowsOnWhenTheCarsInItTurnDifferentWays() {
        var traffic = new AdvancedTraffic(AdvancedDemo.GEOMETRY, List.of(
                car(0, 1, Turn.RIGHT, STOP_LINE - 1, 10, 0), car(1, 1, Turn.STRAIGHT, STOP_LINE - 8, 10, 0),
                car(2, 1, Turn.RIGHT, STOP_LINE - 15, 10, 0), car(3, 1, Turn.STRAIGHT, STOP_LINE - 22, 10, 0)));
        for (int step = 0; !traffic.cars().isEmpty(); step++) {
            assertTrue(step * STEP < 60, "still there: " + traffic.vehicles(1));
            traffic.step(step * STEP, signal(Stage.GREEN, 100));
            assertNobodyTouches(traffic, "at " + step * STEP + ": ");
        }
    }

    /** Whatever the distance when green runs out, even behind a car that slows down for its turn. */
    @Test void nobodyCrossesTheStopLineUnlessGreenLastsLongEnough() {
        double green = 4;
        int entered = 0;
        int refused = 0;
        for (double front = -50; front <= STOP_LINE - 1; front += 0.5) {
            List<AdvancedCar> cars = List.of(car(0, 1, Turn.RIGHT, front, 10, 5),
                    car(1, 1, Turn.STRAIGHT, front - 12, 10, 5));
            var traffic = new AdvancedTraffic(AdvancedDemo.GEOMETRY, cars);
            for (int step = 0; step * STEP < 12; step++) {
                double left = green - step * STEP;
                double[] before = cars.stream().mapToDouble(car -> car.front).toArray();
                traffic.step(step * STEP, left > 0 ? signal(Stage.GREEN, left) : signal(Stage.YELLOW, 3));
                for (int i = 0; i < before.length; i++)
                    if (before[i] <= STOP_LINE && cars.get(i).front > STOP_LINE)
                        assertTrue(left > STEP, "from " + front + ", car " + i + " enters with " + left + " s left");
            }
            for (AdvancedCar car : cars) {
                if (car.front > STOP_LINE) entered++;
                else refused++;
                assertEquals(car.front > STOP_LINE, car.going, "from " + front);
            }
        }
        assertTrue(entered > 5 && refused > 5, entered + " entered, " + refused + " refused");
    }

    @Test void aCarThatIsHeldUpBeforeTheLineWaitsForTheNextGreen() {
        AdvancedCar car = car(0, 0, Turn.STRAIGHT, -60, 10, 9);
        var traffic = new AdvancedTraffic(AdvancedDemo.GEOMETRY, List.of(car));
        int step = 0;
        for (; !car.going; step++) {
            assertTrue(step * STEP < 10);
            traffic.step(step * STEP, signal(Stage.GREEN, 100));
        }
        assertTrue(car.front < STOP_LINE - 10, "commits while it could still stop");
        traffic.blockExit(Approach.SOUTH, car.exitFront() + 10);
        for (int end = step + 20 * TrafficSimulation.STEPS_PER_SECOND; step < end; step++) {
            if (step == end - 10 * TrafficSimulation.STEPS_PER_SECOND) traffic.openExit(Approach.SOUTH);
            traffic.step(step * STEP, signal(Stage.ALL_RED, 0));
            assertTrue(car.front <= STOP_LINE, "enters on red");
        }
        assertFalse(car.going);
        assertTrue(traffic.junctionClear(), "it holds up nobody else");
        for (int end = step + 10 * TrafficSimulation.STEPS_PER_SECOND; step < end; step++)
            traffic.step(step * STEP, signal(Stage.GREEN, 100));
        assertTrue(car.front > STOP_LINE);
    }

    /** The buttons run on the JavaFX thread, so skipping must return even if the junction never clears. */
    @Test void skippingAPhaseGivesUpOnAJunctionThatStaysBlocked() {
        AdvancedRun run = AdvancedDemo.run(55);
        while (run.traffic().cars().stream().noneMatch(car -> inJunction(car)
                && car.movement().exit() == Approach.SOUTH && car.exitFront() < 5)) {
            assertTrue(run.nanos() < 30 * TrafficSimulation.NANOS_PER_SECOND, "nobody goes south");
            run.advanceTo(run.nanos() + AdvancedRun.STEP_NANOS);
        }
        run.traffic().blockExit(Approach.SOUTH, 12);
        PhaseInterval first = run.plan().intervals().getFirst();
        for (int skip = 1; skip <= 2; skip++) {
            assertTimeoutPreemptively(Duration.ofSeconds(30), run::advanceToNextPhase);
            assertTrue(run.holding());
            assertFalse(run.complete());
            assertEquals(first, run.signal().phase());
            assertEquals(Stage.ALL_RED, run.signal().stage());
            for (Approach approach : Approach.values())
                for (Turn turn : Turn.values())
                    assertEquals(SignalAspect.RED, run.signal().aspect(approach, turn));
            assertEquals(first.clearanceEnd(), run.planSeconds(), STEP + 1e-6);
            assertEquals(skip * AdvancedRun.MOST_SKIPPED_HOLD, run.overruns().getFirst(), 2 * STEP);
        }

        run.traffic().openExit(Approach.SOUTH);
        Map<Integer, Double> fronts = new HashMap<>();
        while (run.holding()) {
            for (AdvancedCar car : run.traffic().cars()) fronts.put(car.id, car.front);
            run.advanceTo(run.nanos() + AdvancedRun.STEP_NANOS);
            assertTrue(run.overruns().getFirst() < 200, "does not clear");
            for (AdvancedCar car : run.traffic().cars())
                assertFalse(fronts.getOrDefault(car.id, car.front) <= STOP_LINE && car.front > STOP_LINE,
                        car.movement() + " enters on red");
        }
        assertEquals(run.plan().intervals().get(1), run.signal().phase());
        assertEquals(Stage.GREEN, run.signal().stage());
    }

    /** A01, on every lane of an arm that is full right behind the crosswalk. */
    @ParameterizedTest
    @MethodSource("seeds")
    void aBlockedExitKeepsCarsOutOfTheJunction(long seed) {
        AdvancedRun run = AdvancedDemo.run(seed);
        run.traffic().blockExit(Approach.SOUTH, 14);
        Set<Movement> othersEntered = new HashSet<>();
        boolean[] waitedOnGreen = {false};
        play(run, seed, (now, signal, what) -> {
            for (AdvancedCar car : now.traffic().cars()) {
                boolean toSouth = car.movement().exit() == Approach.SOUTH;
                if (toSouth) {
                    assertFalse(car.going, () -> what + car.movement() + " has no room");
                    assertTrue(car.front <= STOP_LINE, () -> what + car.movement() + " blocks the junction");
                    waitedOnGreen[0] |= car.speed == 0 && car.front > STOP_LINE - 1.5
                            && signal.aspect(car.approach, car.turn()) == SignalAspect.GREEN;
                } else if (inJunction(car)) {
                    othersEntered.add(car.movement());
                }
            }
        });
        assertTrue(waitedOnGreen[0], "seed " + seed);
        assertFalse(othersEntered.isEmpty(), "seed " + seed + ": the other ways stay open");
    }

    /** With room for a single car on each lane, exactly that many go, and all clear the junction. */
    @Test void entryIsLimitedToTheReceivingSpaceAndGoesOnOnceThereIsMore() {
        AdvancedRun run = AdvancedDemo.run(55);
        run.traffic().blockExit(Approach.SOUTH, 20);
        run.advanceTo(30 * TrafficSimulation.NANOS_PER_SECOND);
        List<AdvancedCar> gone = new ArrayList<>(run.traffic().cars().stream()
                .filter(car -> car.going && car.movement().exit() == Approach.SOUTH).toList());
        assertFalse(gone.isEmpty());
        assertTrue(gone.size() <= 2, "one on each lane: " + gone.size());
        for (AdvancedCar car : gone) {
            assertTrue(car.cleared && car.exitRear() >= JUNCTION_EDGE);
            assertTrue(car.exitFront() < 20, "stops behind the traffic ahead");
        }
        run.traffic().openExit(Approach.SOUTH);
        run.advanceTo(33 * TrafficSimulation.NANOS_PER_SECOND);
        assertTrue(run.traffic().cars().stream().filter(car -> car.going
                && car.movement().exit() == Approach.SOUTH).count() > gone.size(), "the queue moves again");
    }

    @Test void aSeedAlwaysGivesTheSameRunHoweverTimeIsPassed() {
        AdvancedRun steady = AdvancedDemo.run(55);
        for (double time : new double[] {0.004, 13.37, 48, 60.0001, 121, 300}) {
            long target = Math.round(time * TrafficSimulation.NANOS_PER_SECOND);
            for (long left = 40; left >= 0; left--) steady.advanceTo(Math.max(0, target - left * 90_000));
            AdvancedRun direct = AdvancedDemo.run(55);
            direct.advanceTo(target);
            assertEquals(direct.vehicles(), steady.vehicles(), "at " + time);
            assertEquals(direct.signal(), steady.signal(), "at " + time);
            assertEquals(direct.nanos(), steady.nanos(), "at " + time);
            assertEquals(direct.overruns(), steady.overruns(), "at " + time);
        }
        assertTrue(steady.complete());
        assertNotEquals(AdvancedDemo.run(3).vehicles(), AdvancedDemo.run(4).vehicles());
    }

    @Test void playbackStepsThroughThePhasesAndEndsAfterTheOverrun() {
        DemoPlayback playback = AdvancedDemo.playback();
        assertEquals(DemoPlayback.State.PAUSED, playback.state());
        for (int phase = 1; phase < 4; phase++) {
            playback.nextPhase();
            assertEquals(Stage.GREEN, playback.signal().stage());
            assertEquals(playback.plan().intervals().get(phase), playback.signal().phase());
            assertEquals(playback.signal().phase().greenStart(), playback.planSeconds(), 2 * STEP);
            assertTrue(playback.seconds() > playback.planSeconds() + 1, "the overrun has really passed");
        }
        playback.nextPhase();
        assertEquals(DemoPlayback.State.COMPLETE, playback.state());
        assertEquals(120 + playback.overrunSeconds(), playback.seconds(), STEP + 1e-6);
        double end = playback.seconds();
        playback.stepSecond();
        assertEquals(end, playback.seconds());

        playback.play();
        assertEquals(0, playback.nanos());
        assertEquals(0, playback.overrunSeconds());
        assertEquals(AdvancedDemo.playback().vehicles(), playback.vehicles());
        playback.advance(Long.MAX_VALUE);
        assertEquals(DemoPlayback.State.COMPLETE, playback.state());
        assertEquals(end, playback.seconds());
    }
}
