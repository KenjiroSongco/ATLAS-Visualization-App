package atlas.simulation;

import static atlas.simulation.ApproachTraffic.BRAKING;
import static atlas.simulation.ApproachTraffic.ENTRY;
import static atlas.simulation.ApproachTraffic.EXIT;
import static atlas.simulation.ApproachTraffic.STANDING_GAP;
import static atlas.simulation.ApproachTraffic.STEP;
import static atlas.simulation.ApproachTraffic.followingSpeed;
import static atlas.simulation.ApproachTraffic.nextSpeed;
import static atlas.simulation.ApproachTraffic.safeSpeed;

import atlas.road.Approach;
import atlas.road.Connection;
import atlas.road.ConnectionPath;
import atlas.road.RoadGeometry;
import atlas.simulation.DemandSchedule.Trip;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Vehicles of all types on a road whose arms may all be different. They keep their distance and commit to
 * entering as in {@link AdvancedTraffic}, but arrive in a lane that permits their turn and stay in it.
 *
 * <p>A vehicle enters only while everything that is still in the junction belongs to the phase that is
 * green. The paths of one phase have been checked to keep apart, for vehicles of every type in the
 * scenario, see {@link VehicleFit}.
 *
 * <p>Whoever finds an approach full waits outside in the order of arrival, and nobody gives up.
 */
final class ScenarioTraffic implements JunctionTraffic {
    /** Spare metres, as a vehicle comes to a stand a little early. */
    private static final double SPARE = 1;
    /** A vehicle that needs more seconds than this to reach the stop line decides later. */
    private static final double LONGEST_ENTRY = 10;

    /** One arm's lanes, each front to back. */
    private static final class Arm {
        final double crosswalkNear;
        final List<List<ScenarioCar>> inbound = new ArrayList<>();
        /** Those who are not on the road yet, in the order of arrival. */
        final List<Queue<ScenarioCar>> outside = new ArrayList<>();
        /** Everyone committed to leave by each lane, from the moment the room is reserved. */
        final List<List<ScenarioCar>> outbound = new ArrayList<>();
        /** Where traffic beyond the view has come to a stand, or infinity. */
        double blockedAt = Double.POSITIVE_INFINITY;

        Arm(RoadGeometry geometry, Approach approach) {
            crosswalkNear = geometry.arm(approach).crosswalkNear();
            for (int i = 0; i < geometry.layout().arm(approach).inboundLanes(); i++) {
                inbound.add(new ArrayList<>());
                outside.add(new ArrayDeque<>());
            }
            for (int i = 0; i < geometry.layout().arm(approach).outboundLanes(); i++)
                outbound.add(new ArrayList<>());
        }
    }

    private final Map<Approach, Arm> arms = new EnumMap<>(Approach.class);
    /** Those on the road now. */
    private final List<ScenarioCar> cars = new ArrayList<>();
    /** The time of the last step. */
    private double now;

    /** @param trips every vehicle of the run, in the order of arrival on each arm */
    ScenarioTraffic(RoadGeometry geometry, List<Trip> trips) {
        for (Approach approach : Approach.values()) arms.put(approach, new Arm(geometry, approach));
        Map<Connection, ConnectionPath> paths = new HashMap<>();
        for (Trip trip : trips) {
            var car = new ScenarioCar(trip, paths.computeIfAbsent(trip.connection(), geometry::path));
            if (!trip.waitsAtStart() || !placeInQueue(car, trip.extraGap())) outside(car).add(car);
        }
    }

    /** Lines a vehicle up behind those that wait already, unless the lane is full. */
    private boolean placeInQueue(ScenarioCar car, double extraGap) {
        List<ScenarioCar> lane = inbound(car);
        double front = lane.isEmpty() ? car.stopAt() : lane.getLast().rear() - STANDING_GAP - extraGap;
        if (front < ENTRY || !outside(car).isEmpty()) return false;
        car.place(front, 0);
        lane.add(car);
        cars.add(car);
        return true;
    }

    private List<ScenarioCar> inbound(ScenarioCar car) {
        return arms.get(car.approach()).inbound.get(car.lane());
    }

    private Queue<ScenarioCar> outside(ScenarioCar car) {
        return arms.get(car.approach()).outside.get(car.lane());
    }

    private Arm exitArm(ScenarioCar car) {
        return arms.get(car.movement().exit());
    }

    private List<ScenarioCar> outbound(ScenarioCar car) {
        return exitArm(car).outbound.get(car.path.connection().target());
    }

    /** Unmodifiable. */
    List<ScenarioCar> cars() {
        return Collections.unmodifiableList(cars);
    }

    /** Stops the traffic leaving on an arm, on all lanes, at a distance from the centre. */
    void blockExit(Approach arm, double distance) {
        arms.get(arm).blockedAt = distance;
    }

    void openExit(Approach arm) {
        arms.get(arm).blockedAt = Double.POSITIVE_INFINITY;
    }

    @Override public int waitingOutside() {
        int waiting = 0;
        for (Arm arm : arms.values())
            for (Queue<ScenarioCar> lane : arm.outside)
                for (ScenarioCar car : lane) {
                    if (car.arrival > now) break;
                    waiting++;
                }
        return waiting;
    }

    @Override public boolean junctionClear() {
        for (ScenarioCar car : cars) if (car.going && !car.cleared) return false;
        return true;
    }

    @Override public List<Vehicle> vehicles(double part) {
        return cars.stream().map(car -> car.vehicle(part)).toList();
    }

    /** Everyone first chooses a speed and then moves. */
    @Override public void step(double now, SignalStatus signal) {
        this.now = now;
        for (Arm arm : arms.values())
            for (int lane = 0; lane < arm.inbound.size(); lane++) admit(arm.outside.get(lane), arm.inbound.get(lane));
        for (ScenarioCar car : cars) chooseSpeed(car, signal);
        for (ScenarioCar car : cars) ApproachTraffic.move(car, car.chosenSpeed);
        for (ScenarioCar car : cars) release(car);
        cars.removeIf(ScenarioTraffic::hasLeft);
    }

    /** Lets the first one outside a lane in, once there is room for it to do so at a fair speed. */
    private void admit(Queue<ScenarioCar> outside, List<ScenarioCar> lane) {
        ScenarioCar car = outside.peek();
        if (car == null || car.arrival > now) return;
        double limit = Double.POSITIVE_INFINITY;
        if (!lane.isEmpty()) {
            ScenarioCar leader = lane.getLast();
            if (leader.rear() - STANDING_GAP < ENTRY) return;
            limit = followingSpeed(ENTRY, leader.rear(), leader.speed);
        }
        if (limit < ApproachTraffic.MIN_ENTRY_SPEED) return;
        car.place(ENTRY, Math.min(car.topSpeed, limit));
        lane.add(outside.remove());
        cars.add(car);
    }

    private static boolean hasLeft(ScenarioCar car) {
        return car.cleared && car.exitRear() > EXIT;
    }

    /** Gives up the lanes and the room that a vehicle no longer needs after its move. */
    private void release(ScenarioCar car) {
        if (car.going && !car.cleared && car.rear() >= car.path.clearPosition()) {
            car.cleared = true;
            inbound(car).remove(car);
        }
        if (hasLeft(car)) outbound(car).remove(car);
    }

    private void chooseSpeed(ScenarioCar car, SignalStatus signal) {
        double stopping = safeSpeed(car.stopAt() - car.front, 0, ApproachTraffic.STOP_HEADWAY);
        // Only if its exit was blocked after it committed. Otherwise it has crossed the line by now.
        if (car.going && !car.pastStopLine() && car.speed <= stopping && !green(car, signal)) {
            car.going = false;
            outbound(car).remove(car);
        }
        double limit = limit(car);
        double speed = nextSpeed(car, car.speed, limit);
        if (!car.going) {
            // Decided at the last moment from which it could still stop.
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

    private static boolean green(ScenarioCar car, SignalStatus signal) {
        return signal.aspect(car.approach(), car.movement().turn()) == SignalAspect.GREEN;
    }

    /** From everything but the stop line. */
    private double limit(ScenarioCar car) {
        double limit = car.turningLimit();
        ScenarioCar ahead = inboundLeader(car);
        if (ahead != null) limit = Math.min(limit, followingSpeed(car.front, ahead.rear(), ahead.speed));
        return car.going ? Math.min(limit, exitLimit(car)) : limit;
    }

    /**
     * The one ahead in its lane, or null. Those that turn another way count until they are clear. A cleared
     * vehicle has left its inbound lane, and whoever is still there is behind it.
     */
    private ScenarioCar inboundLeader(ScenarioCar car) {
        if (car.cleared) return null;
        List<ScenarioCar> lane = inbound(car);
        int place = lane.indexOf(car);
        return place > 0 ? lane.get(place - 1) : null;
    }

    /** The one ahead of it in its exit lane, or null. Whoever has not committed yet comes after them all. */
    private ScenarioCar exitLeader(ScenarioCar car) {
        List<ScenarioCar> lane = outbound(car);
        int place = lane.indexOf(car);
        if (place < 0) place = lane.size();
        return place > 0 ? lane.get(place - 1) : null;
    }

    private double exitLimit(ScenarioCar car) {
        double limit = Double.POSITIVE_INFINITY;
        ScenarioCar ahead = exitLeader(car);
        if (ahead != null) limit = followingSpeed(car.exitFront(), ahead.exitRear(), ahead.speed);
        double blockedAt = exitArm(car).blockedAt;
        return blockedAt < car.exitRear() ? limit : Math.min(limit, followingSpeed(car.exitFront(), blockedAt, 0));
    }

    private boolean mayEnter(ScenarioCar car, SignalStatus signal) {
        if (!green(car, signal)) return false;
        ScenarioCar ahead = inboundLeader(car);
        if (ahead != null && !ahead.going) return false;
        for (ScenarioCar other : cars)
            if (other.going && !other.cleared && !signal.served().contains(other.movement())) return false;
        // Behind a slow vehicle in the exit lane, it first slows down as if for the stop line.
        return exitLimit(car) >= car.speed - BRAKING * STEP
                && hasReceivingSpace(car) && crossesOnGreen(car, signal);
    }

    /** Whether it could leave the conflict area even if all traffic ahead of it came to a stand. */
    private boolean hasReceivingSpace(ScenarioCar car) {
        double end = exitArm(car).blockedAt;
        for (ScenarioCar other : outbound(car))
            if (other.exitRear() < end) end -= STANDING_GAP + other.length;
        return end - STANDING_GAP - car.length >= exitArm(car).crosswalkNear + SPARE;
    }

    /**
     * Plays the vehicle and everyone who can hold it up forward to its crossing of the stop line. They are
     * all committed, so this is what will happen unless an exit is blocked meanwhile. Those that clear the
     * junction in this time stay in their lane's list here, which can only make it seem slower.
     */
    private boolean crossesOnGreen(ScenarioCar car, SignalStatus signal) {
        List<ScenarioCar> moving = List.copyOf(withAllAhead(car));
        double[] fronts = moving.stream().mapToDouble(other -> other.front).toArray();
        double[] speeds = moving.stream().mapToDouble(other -> other.speed).toArray();
        double[] next = new double[speeds.length];
        // The step in which it crosses must still end on green, as the crossing is seen during that step.
        double left = Math.min(signal.remainingSeconds(), LONGEST_ENTRY) - STEP;
        for (; left > GroupSignals.ROUNDING && !car.pastStopLine(); left -= STEP) {
            for (int i = 0; i < next.length; i++) {
                ScenarioCar other = moving.get(i);
                double limit = limit(other);
                if (other == car) limit = Math.min(limit, exitLimit(car));
                next[i] = nextSpeed(other, other.speed, limit);
            }
            for (int i = 0; i < next.length; i++) {
                moving.get(i).speed = next[i];
                moving.get(i).front += next[i] * STEP;
            }
        }
        boolean crosses = car.pastStopLine();
        for (int i = 0; i < next.length; i++) {
            moving.get(i).front = fronts[i];
            moving.get(i).speed = speeds[i];
        }
        return crosses;
    }

    /** The vehicle, those it follows, those they follow and so on. */
    private Collection<ScenarioCar> withAllAhead(ScenarioCar car) {
        Set<ScenarioCar> found = new LinkedHashSet<>();
        Deque<ScenarioCar> open = new ArrayDeque<>(List.of(car));
        while (!open.isEmpty()) {
            ScenarioCar next = open.pop();
            if (!found.add(next)) continue;
            for (ScenarioCar ahead : new ScenarioCar[] {inboundLeader(next), exitLeader(next)})
                if (ahead != null) open.push(ahead);
        }
        return found;
    }
}
