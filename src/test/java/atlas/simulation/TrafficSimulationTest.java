package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.Lane.Flow;
import atlas.road.Point;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Checks how the cars drive, at every step of the cycle and for many seeds. */
class TrafficSimulationTest {
    private static final long STEP_NANOS = TrafficSimulation.NANOS_PER_SECOND / TrafficSimulation.STEPS_PER_SECOND;
    private static final int STEPS = 120 * TrafficSimulation.STEPS_PER_SECOND;
    private static final double STOP_LINE = -T12Demo.GEOMETRY.stopLineDistance();
    private static final double HALF_ROAD = T12Demo.GEOMETRY.inboundWidth();

    /** Includes 12, which the demonstration uses. */
    static LongStream seeds() {
        return LongStream.range(0, 25);
    }

    private static TrafficSimulation traffic(long seed) {
        return new TrafficSimulation(T12Demo.GEOMETRY, T12Demo.SIGNALS, seed);
    }

    private static long nanos(double seconds) {
        return Math.round(seconds * TrafficSimulation.NANOS_PER_SECOND);
    }

    private static List<Vehicle> at(TrafficSimulation traffic, double seconds) {
        traffic.advanceTo(nanos(seconds));
        return traffic.vehicles();
    }

    private static List<Vehicle> on(Approach approach, List<Vehicle> vehicles) {
        return vehicles.stream().filter(car -> car.approach() == approach).toList();
    }

    private static List<Vehicle> waiting(Approach approach, List<Vehicle> vehicles) {
        return on(approach, vehicles).stream()
                .filter(car -> car.speed() == 0 && car.front() < STOP_LINE).toList();
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void carsNeverTouchNorEnterWithoutGreenNorMeetInTheJunction(long seed) {
        TrafficSimulation traffic = traffic(seed);
        Map<Integer, Vehicle> before = new HashMap<>();
        for (int step = 0; step <= STEPS; step++) {
            traffic.advanceTo(step * STEP_NANOS);
            double time = (double) step / TrafficSimulation.STEPS_PER_SECOND;
            // The signal during the step that led here.
            SignalStatus signal = T12Demo.SIGNALS.at(
                    (double) Math.max(0, step - 1) / TrafficSimulation.STEPS_PER_SECOND);
            Map<Integer, Vehicle> now = new HashMap<>();
            Vehicle ahead = null;
            Approach inJunction = null;
            for (Vehicle car : traffic.vehicles()) {
                String what = "seed " + seed + " at " + time + ": " + car;
                if (ahead != null && ahead.approach() == car.approach())
                    assertTrue(ahead.rear() - car.front() > 1.9, what + " is too close to " + ahead);
                if (car.front() > -HALF_ROAD && car.rear() < HALF_ROAD) {
                    assertTrue(inJunction == null || inJunction == car.approach(),
                            what + " meets cars from " + inJunction);
                    inJunction = car.approach();
                }
                Vehicle earlier = before.get(car.id());
                if (earlier != null) assertDrivesProperly(earlier, car, signal, what);
                now.put(car.id(), car);
                ahead = car;
            }
            before = now;
        }
    }

    private static void assertDrivesProperly(
            Vehicle earlier, Vehicle car, SignalStatus signal, String what) {
        assertTrue(car.front() >= earlier.front(), what + " went backwards");
        if (earlier.front() <= STOP_LINE && car.front() > STOP_LINE)
            assertEquals(SignalAspect.GREEN, signal.aspect(car.approach()), what + " entered");
        assertTrue(car.speed() <= 14, what + " is too fast");
        double change = (car.speed() - earlier.speed()) * TrafficSimulation.STEPS_PER_SECOND;
        assertTrue(change < 2.5, what + " speeds up by " + change);
        // The last crawl to a standstill ends at once.
        if (earlier.speed() > 0.2) assertTrue(change > -3.5, what + " brakes by " + change);
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void theJunctionIsEmptyWheneverAGreenStarts(long seed) {
        TrafficSimulation traffic = traffic(seed);
        for (PhaseInterval phase : T12Demo.PLAN.intervals())
            for (Vehicle car : at(traffic, phase.greenStart()))
                assertTrue(car.front() <= STOP_LINE || car.rear() >= HALF_ROAD,
                        "seed " + seed + " at " + phase.greenStart() + ": " + car);
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void queuesWaitGrowAndAreServedByTheirGreen(long seed) {
        TrafficSimulation traffic = traffic(seed);
        Map<Approach, List<Vehicle>> initial = traffic.vehicles().stream()
                .filter(car -> car.speed() == 0).collect(Collectors.groupingBy(Vehicle::approach));
        for (int i = 0; i < 4; i++) {
            Approach approach = Approach.values()[i];
            PhaseInterval phase = T12Demo.PLAN.intervals().get(i);
            String what = "seed " + seed + " " + approach;
            List<Vehicle> queue = initial.get(approach);
            assertNotNull(queue, what + " has a queue at the start");

            List<Vehicle> atGreen = waiting(approach, at(traffic, phase.greenStart()));
            if (i > 0) {
                assertTrue(atGreen.size() > queue.size(), what + " queue grows on red");
                assertEquals(queue, atGreen.subList(0, queue.size()), what + " keeps its order and place");
            }
            assertEquals(STOP_LINE - 1, atGreen.getFirst().front(), 0.1, what + " first car");
            for (Vehicle car : atGreen) assertTrue(car.braking(), what + " brake lights");

            Map<Integer, Vehicle> after = on(approach, at(traffic, phase.greenEnd())).stream()
                    .collect(Collectors.toMap(Vehicle::id, car -> car));
            for (Vehicle car : queue)
                if (after.containsKey(car.id())) assertTrue(after.get(car.id()).front() > STOP_LINE,
                        what + " did not discharge " + car);
        }
    }

    @Test void aCarSlowsForTheQueueWithItsBrakeLightsOn() {
        TrafficSimulation traffic = traffic(12);
        boolean seen = false;
        for (double time = 0; time < 40; time += 0.25)
            for (Vehicle car : on(Approach.EAST, at(traffic, time)))
                seen |= car.speed() > 2 && car.braking();
        assertTrue(seen);
    }

    @Test void carsHaveRealisticSizesAndStayInTheMiddleOfTheirLanes() {
        TrafficSimulation traffic = traffic(12);
        for (int time = 0; time <= 120; time += 3)
            for (Vehicle car : at(traffic, time)) {
                assertTrue(car.length() >= 4 && car.length() <= 5, car.toString());
                assertTrue(car.width() >= 1.6 && car.width() <= 1.9, car.toString());
                assertTrue(car.variant() >= 0 && car.variant() < Vehicle.VARIANTS, car.toString());
                assertEquals(T12Demo.GEOMETRY.lane(car.approach(), Flow.INBOUND, 0).heading(), car.heading());
                Point expected = car.approach().pointAt(
                        -(car.front() - car.length() / 2), T12Demo.GEOMETRY.laneWidth() / 2);
                assertEquals(expected.x(), car.centre().x(), 1e-9, car.toString());
                assertEquals(expected.y(), car.centre().y(), 1e-9, car.toString());
            }
    }

    @Test void howATimeIsReachedDoesNotMatter() {
        TrafficSimulation steady = traffic(12);
        for (double time : new double[] {0.004, 13.37, 42.5, 47.5, 90.0001, 120}) {
            for (long left = 40; left >= 0; left--) steady.advanceTo(Math.max(0, nanos(time) - left * 90_000));
            assertEquals(at(traffic(12), time), steady.vehicles(), "at " + time);
        }
    }

    @Test void positionsBetweenStepsAreInterpolated() {
        TrafficSimulation traffic = traffic(12);
        List<Vehicle> before = at(traffic, 10);
        traffic.advanceTo(nanos(10) + STEP_NANOS / 2);
        List<Vehicle> between = traffic.vehicles();
        traffic.advanceTo(nanos(10) + STEP_NANOS);
        List<Vehicle> after = traffic.vehicles();
        Map<Integer, Double> fronts = between.stream().collect(Collectors.toMap(Vehicle::id, Vehicle::front));
        Map<Integer, Double> later = after.stream().collect(Collectors.toMap(Vehicle::id, Vehicle::front));
        int compared = 0;
        for (Vehicle car : before) {
            if (!fronts.containsKey(car.id()) || !later.containsKey(car.id())) continue;
            assertEquals((car.front() + later.get(car.id())) / 2, fronts.get(car.id()), 1e-6);
            compared++;
        }
        assertTrue(compared > 5);
    }

    @Test void theSeedDecidesTheTraffic() {
        for (double time : new double[] {0, 60}) {
            assertEquals(at(traffic(3), time), at(traffic(3), time));
            assertNotEquals(at(traffic(3), time), at(traffic(4), time));
        }
    }

    @Test void timeCannotGoBack() {
        TrafficSimulation traffic = traffic(12);
        traffic.advanceTo(100);
        traffic.advanceTo(100);
        assertThrows(IllegalArgumentException.class, () -> traffic.advanceTo(99));
    }
}
