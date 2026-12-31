package atlas.simulation;

import static atlas.simulation.ApproachTraffic.BRAKING;
import static atlas.simulation.ApproachTraffic.STANDING_GAP;
import static atlas.simulation.ApproachTraffic.STEP;
import static atlas.simulation.ApproachTraffic.followingSpeed;
import static atlas.simulation.ApproachTraffic.nextSpeed;
import static atlas.simulation.ApproachTraffic.safeSpeed;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/**
 * Cars on several lanes that change lane, turn and share the junction. They keep their distance in the
 * same way as in {@link ApproachTraffic}. In every step all cars first choose a speed and then move.
 *
 * <p>The stop line holds every car back until it commits to entering. It does so at the last moment from
 * which it could still stop, and only if its movement is green, it will cross the line before the green
 * ends, everyone ahead in its lane is committed, no conflicting car is still in the junction and there is
 * room for it beyond the junction. Committing reserves that room. It is not checked whether the car will
 * have left when the clearance ends: the signals wait for that, see {@link GroupSignals}.
 */
final class AdvancedTraffic {
    /** In metres per second squared, sideways in a turn. */
    private static final double CORNERING = 2.5;
    /** For slowing down early, such as before a turn. */
    private static final double EASY_BRAKING = 2;

    /** Metres of lane change per metre per second, which limits the sideways acceleration to 3 m/s². */
    private static final double CHANGE_SECONDS = 2.4;
    private static final double MIN_CHANGE_LENGTH = 12;
    /** A lane change ends at least this far before the place where the first car waits. */
    private static final double CHANGE_END_BEFORE_STOP = 3;
    /** Spare metres, as a car comes to a stand a little early. */
    private static final double SPARE = 1;
    /** A driver looking for a gap slows down for the other lane, but not below this speed. */
    private static final double MERGING_SPEED = 5;
    private static final double MERGING_BRAKING = 2.5;

    /** A car that needs more seconds than this to reach the stop line decides later. */
    private static final double LONGEST_ENTRY = 10;

    /** One arm's lanes, each front to back. A car changing lane is in both of its inbound lanes. */
    private static final class Arm {
        final List<List<AdvancedCar>> inbound = new ArrayList<>();
        final List<Queue<AdvancedCar>> arriving = new ArrayList<>();
        /** Everyone committed to leave by each lane, from the moment the room is reserved. */
        final List<List<AdvancedCar>> outbound = new ArrayList<>();
        /** Where traffic beyond the view has come to a stand, or infinity. */
        double blockedAt = Double.POSITIVE_INFINITY;

        Arm(int lanes) {
            for (int i = 0; i < lanes; i++) {
                inbound.add(new ArrayList<>());
                arriving.add(new ArrayDeque<>());
                outbound.add(new ArrayList<>());
            }
        }
    }

    private final int lanes;
    private final double stopLine;
    private final double stopAt;
    private final double latestChangeEnd;
    /** Distance from the centre at which an exit lane begins. The area inside is the conflict area. */
    private final double junctionEdge;
    private final Map<Approach, Arm> arms = new EnumMap<>(Approach.class);
    /** Those on the road now. */
    private final List<AdvancedCar> cars = new ArrayList<>();

    /** @param traffic every car of the run. Those that arrive at 0 are on the road already. */
    AdvancedTraffic(IntersectionGeometry geometry, List<AdvancedCar> traffic) {
        lanes = geometry.inboundLanes();
        stopLine = -geometry.stopLineDistance();
        stopAt = ApproachTraffic.stopAt(geometry);
        latestChangeEnd = stopAt - CHANGE_END_BEFORE_STOP;
        junctionEdge = geometry.crosswalkNear();
        for (Approach approach : Approach.values()) arms.put(approach, new Arm(lanes));
        traffic.stream().filter(car -> car.arrival <= 0)
                .sorted(Comparator.comparingDouble((AdvancedCar car) -> -car.front)).forEach(car -> {
                    inbound(car).add(car);
                    cars.add(car);
                });
        traffic.stream().filter(car -> car.arrival > 0)
                .sorted(Comparator.comparingDouble((AdvancedCar car) -> car.arrival))
                .forEach(car -> arms.get(car.approach).arriving.get(car.lane()).add(car));
    }

    private List<AdvancedCar> inbound(AdvancedCar car) {
        return arms.get(car.approach).inbound.get(car.lane());
    }

    private Arm exitArm(AdvancedCar car) {
        return arms.get(car.movement().exit());
    }

    private List<AdvancedCar> outbound(AdvancedCar car) {
        return exitArm(car).outbound.get(car.path().lane());
    }

    /** Unmodifiable. */
    List<AdvancedCar> cars() {
        return Collections.unmodifiableList(cars);
    }

    /** Stops the traffic leaving on an arm, on all lanes, at a distance from the centre. */
    void blockExit(Approach arm, double distance) {
        arms.get(arm).blockedAt = distance;
    }

    void openExit(Approach arm) {
        arms.get(arm).blockedAt = Double.POSITIVE_INFINITY;
    }

    /** Whether every car that committed to enter has its rear out of the conflict area. */
    boolean junctionClear() {
        for (AdvancedCar car : cars) if (car.going && !car.cleared) return false;
        return true;
    }

    /** @param part how far to go from the last step but one (0) to the last step (1) */
    List<Vehicle> vehicles(double part) {
        return cars.stream().map(car -> car.vehicle(part)).toList();
    }

    /** Moves everything on by one step from the given time. The signal is the one at that time. */
    void step(double now, SignalStatus signal) {
        for (Arm arm : arms.values())
            for (int lane = 0; lane < lanes; lane++) admit(arm.arriving.get(lane), arm.inbound.get(lane), now);
        for (AdvancedCar car : cars) if (!car.going && car.inWrongLane()) seekLane(car);
        for (AdvancedCar car : cars) chooseSpeed(car, signal);
        for (AdvancedCar car : cars) ApproachTraffic.move(car, car.chosenSpeed);
        for (AdvancedCar car : cars) release(car);
        cars.removeIf(car -> car.cleared && car.exitRear() > ApproachTraffic.EXIT);
    }

    private void admit(Queue<AdvancedCar> arriving, List<AdvancedCar> lane, double now) {
        AdvancedCar car = arriving.peek();
        if (car == null || car.arrival > now) return;
        double limit = Double.POSITIVE_INFINITY;
        if (!lane.isEmpty()) {
            AdvancedCar leader = lane.getLast();
            if (leader.rear() - STANDING_GAP < ApproachTraffic.ENTRY) return;
            limit = followingSpeed(ApproachTraffic.ENTRY, leader.rear(), leader.speed);
        }
        if (limit < ApproachTraffic.MIN_ENTRY_SPEED) return;
        car.place(ApproachTraffic.ENTRY, Math.min(car.topSpeed, limit));
        lane.add(arriving.remove());
        cars.add(car);
    }

    /** Gives up the lanes and the room that a car no longer needs after its move. */
    private void release(AdvancedCar car) {
        if (car.laneChangeDone()) {
            arms.get(car.approach).inbound.get(car.changingFrom()).remove(car);
            car.endLaneChange();
        }
        if (car.going && !car.cleared && car.exitRear() >= junctionEdge) {
            car.cleared = true;
            inbound(car).remove(car);
        }
        if (car.cleared && car.exitRear() > ApproachTraffic.EXIT) outbound(car).remove(car);
    }

    /** Starts a lane change if there is a gap, one car at a time on each arm. */
    private void seekLane(AdvancedCar car) {
        if (car.changingLane()) return;
        if (car.front + MIN_CHANGE_LENGTH > latestChangeEnd) {
            car.giveUpTurning();
            return;
        }
        double length = Math.max(MIN_CHANGE_LENGTH, CHANGE_SECONDS * car.speed);
        if (car.front < car.moveOverAt || car.front + length > latestChangeEnd) return;
        for (AdvancedCar other : cars)
            if (other.approach == car.approach && other.changingLane()) return;
        List<AdvancedCar> target = arms.get(car.approach).inbound.get(car.nextLane());
        if (!leavesRoomAhead(car, inbound(car), length) || !leavesRoomAhead(car, target, length)
                || !leavesRoomBehind(car, target)) return;
        int place = 0;
        while (place < target.size() && target.get(place).front > car.front) place++;
        target.add(place, car);
        car.startLaneChange(length);
    }

    /** The slowing down of one step, which following another car at the limit always involves. */
    private static double tolerated(double speed) {
        return speed - BRAKING * STEP;
    }

    /** Whether the change could be finished even if everyone ahead in the lane braked to a stand now. */
    private static boolean leavesRoomAhead(AdvancedCar car, List<AdvancedCar> lane, double length) {
        for (AdvancedCar other : lane) {
            if (other == car || other.front <= car.front) continue;
            double standsAt = other.rear() + other.speed * other.speed / (2 * BRAKING);
            if (other.rear() - STANDING_GAP < car.front
                    || car.front + length > standsAt - STANDING_GAP - SPARE
                    || followingSpeed(car.front, other.rear(), other.speed) < tolerated(car.speed)) return false;
        }
        return true;
    }

    /** Whether nobody behind in the lane would have to brake hard, or is already bound to enter. */
    private static boolean leavesRoomBehind(AdvancedCar car, List<AdvancedCar> lane) {
        for (AdvancedCar other : lane) {
            if (other.front > car.front) continue;
            if (other.going || car.rear() - STANDING_GAP < other.front
                    || followingSpeed(other.front, car.rear(), car.speed) < tolerated(other.speed)) return false;
        }
        return true;
    }

    private void chooseSpeed(AdvancedCar car, SignalStatus signal) {
        double stopping = safeSpeed(stopAt - car.front, 0, ApproachTraffic.STOP_HEADWAY);
        // Only if its exit was blocked after it committed. Otherwise it has crossed the line by now.
        if (car.going && car.front <= stopLine && car.speed <= stopping && !green(car, signal)) {
            car.going = false;
            outbound(car).remove(car);
        }
        double limit = limit(car);
        double speed = nextSpeed(car, car.speed, limit);
        if (!car.going) {
            boolean mustDecide = speed > stopping || stopping < ApproachTraffic.MOVING_OFF;
            if (mustDecide && mayEnter(car, signal)) {
                car.going = true;
                outbound(car).add(car);
                limit = Math.min(limit, exitLimit(car));
            } else {
                limit = Math.min(limit, stopping);
            }
            speed = nextSpeed(car, car.speed, limit);
        }
        car.chosenSpeed = speed;
    }

    private static boolean green(AdvancedCar car, SignalStatus signal) {
        return signal.aspect(car.approach, car.turn()) == SignalAspect.GREEN;
    }

    /** From everything but the stop line. */
    private double limit(AdvancedCar car) {
        double limit = turningLimit(car);
        // A cleared car has left its inbound lane, and whoever is still there is behind it.
        if (!car.cleared) limit = Math.min(limit, inboundLimit(car));
        return car.going ? Math.min(limit, exitLimit(car)) : limit;
    }

    private static double turningLimit(AdvancedCar car) {
        var path = car.path();
        if (car.front - car.length / 2 > path.curveEnd()) return Double.POSITIVE_INFINITY;
        double before = Math.max(0, path.curveStart() - car.front);
        return Math.sqrt(CORNERING * path.radius() + 2 * EASY_BRAKING * before);
    }

    /** For a car that is in its inbound lane's list, which it is until it has cleared the junction. */
    private double inboundLimit(AdvancedCar car) {
        // Cars that turn another way stay in this list, and so count as leaders, until they are clear.
        double limit = limitBehind(car, inbound(car));
        List<List<AdvancedCar>> inbound = arms.get(car.approach).inbound;
        if (car.changingLane())
            return Math.min(Math.min(limit, limitBehind(car, inbound.get(car.changingFrom()))),
                    car.changeLength() / CHANGE_SECONDS);
        return !car.going && car.inWrongLane()
                ? Math.min(limit, mergingLimit(car, inbound.get(car.nextLane()))) : limit;
    }

    /** Behind those who leave by the same lane. A car that has not committed yet comes after them all. */
    private double exitLimit(AdvancedCar car) {
        double limit = Double.POSITIVE_INFINITY;
        double exitFront = car.exitFront();
        for (AdvancedCar ahead : outbound(car)) {
            if (ahead == car) break;
            limit = Math.min(limit, followingSpeed(exitFront, ahead.exitRear(), ahead.speed));
        }
        double blockedAt = exitArm(car).blockedAt;
        return blockedAt < car.exitRear() ? limit : Math.min(limit, followingSpeed(exitFront, blockedAt, 0));
    }

    private static double limitBehind(AdvancedCar car, List<AdvancedCar> lane) {
        double limit = Double.POSITIVE_INFINITY;
        for (AdvancedCar ahead : lane) {
            if (ahead == car) break;
            limit = Math.min(limit, followingSpeed(car.front, ahead.rear(), ahead.speed));
        }
        return limit;
    }

    /** Slows gently for the cars ahead in the lane that the driver wants to be in. */
    private static double mergingLimit(AdvancedCar car, List<AdvancedCar> lane) {
        double limit = Double.POSITIVE_INFINITY;
        for (AdvancedCar ahead : lane)
            if (ahead.rear() > car.front)
                limit = Math.min(limit, followingSpeed(car.front, ahead.rear(), ahead.speed));
        return Math.max(limit, Math.max(MERGING_SPEED, car.speed - MERGING_BRAKING * STEP));
    }

    private boolean mayEnter(AdvancedCar car, SignalStatus signal) {
        if (car.changingLane() || car.inWrongLane() || !green(car, signal)) return false;
        for (AdvancedCar ahead : inbound(car)) {
            if (ahead == car) break;
            if (!ahead.going) return false;
        }
        for (AdvancedCar other : cars)
            if (other.going && !other.cleared && !car.movement().compatibleWith(other.movement())) return false;
        return hasReceivingSpace(car) && crossesOnGreen(car, signal);
    }

    /**
     * Plays the car and everyone already committed forward to its crossing of the stop line. Nobody else
     * can hold it up, so this is what will happen unless an exit is blocked meanwhile. Cars that clear
     * the junction in this time stay in their lane's list here, which can only make it seem slower.
     */
    private boolean crossesOnGreen(AdvancedCar car, SignalStatus signal) {
        List<AdvancedCar> moving = cars.stream().filter(other -> other.going || other == car).toList();
        double[] fronts = moving.stream().mapToDouble(other -> other.front).toArray();
        double[] speeds = moving.stream().mapToDouble(other -> other.speed).toArray();
        double[] next = new double[speeds.length];
        // The step in which it crosses must still end on green, as the crossing is seen during that step.
        double left = Math.min(signal.remainingSeconds(), LONGEST_ENTRY) - STEP;
        for (; left > GroupSignals.ROUNDING && car.front <= stopLine; left -= STEP) {
            for (int i = 0; i < next.length; i++) {
                AdvancedCar other = moving.get(i);
                double limit = limit(other);
                if (other == car) limit = Math.min(limit, exitLimit(car));
                next[i] = nextSpeed(other, other.speed, limit);
            }
            for (int i = 0; i < next.length; i++) {
                moving.get(i).speed = next[i];
                moving.get(i).front += next[i] * STEP;
            }
        }
        boolean crosses = car.front > stopLine;
        for (int i = 0; i < next.length; i++) {
            moving.get(i).front = fronts[i];
            moving.get(i).speed = speeds[i];
        }
        return crosses;
    }

    /** Whether the car could leave the conflict area even if all traffic ahead of it came to a stand. */
    private boolean hasReceivingSpace(AdvancedCar car) {
        double end = exitArm(car).blockedAt;
        for (AdvancedCar other : outbound(car))
            if (other.exitRear() < end) end -= STANDING_GAP + other.length;
        return end - STANDING_GAP - car.length >= junctionEdge + SPARE;
    }
}
