package atlas.simulation;

import atlas.PhaseInterval;
import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Lane;
import atlas.road.Lane.Flow;
import atlas.road.Point;
import java.util.List;

/**
 * The cars that arrive on one approach and drive straight on, in single file.
 *
 * <p>Every step each car takes the highest speed from which it could still stop behind the car ahead,
 * even if that one braked as hard as cars here ever do. This keeps cars apart without a separate
 * collision check. The stop line is a second obstacle, which a car may pass only on green and only if
 * playing the lane forward shows that it will cross the line before yellow and leave the junction
 * before the next green. Nothing therefore enters on yellow or red, and the junction is empty whenever
 * another approach starts.
 */
final class ApproachTraffic {
    /** Seconds per step. A power of two, so that step times are exact. */
    static final double STEP = 1.0 / TrafficSimulation.STEPS_PER_SECOND;

    /** Where cars appear, in metres before the centre. Beyond the view in any usual window. */
    static final double ENTRY = -150;
    private static final double EXIT = 150;
    /** A car waits outside until there is room for it and it can enter at least this fast. */
    private static final double MIN_ENTRY_SPEED = 2;

    /** In metres per second squared. */
    private static final double BRAKING = 3;
    /** Seconds kept to the car ahead, on top of the braking distance. */
    private static final double HEADWAY = 1.2;
    /** The same for the stop line. Less than HEADWAY, so that cars reach their decision in order. */
    private static final double STOP_HEADWAY = 0.5;
    static final double STANDING_GAP = 2;
    /** Between the stop line and a waiting car. The painted line takes the first 0.5 m of it. */
    private static final double STOP_MARGIN = 1;
    /** A car that may go no faster than this stops, instead of creeping up ever more slowly. */
    private static final double CREEP = 0.1;
    /** A standing car waits until it may go this fast, so a queue does not shuffle to close small gaps. */
    private static final double MOVING_OFF = 0.65;

    /** Brake lights come on above this deceleration, or when slowing below this speed. */
    private static final double VISIBLE_BRAKING = 0.5;
    private static final double VISIBLE_SLOWNESS = 0.5;

    private final Approach approach;
    private final Lane inbound;
    private final Lane outbound;
    private final double stopLine;
    private final double stopAt;
    /** A car is out of the way of the other approaches once its rear has passed this. */
    private final double junctionEnd;

    /** Every car of the whole run, in driving order. Those on the road are first to entered - 1. */
    private final List<Car> cars;
    private int first;
    private int entered;

    private final double[] trialFronts;
    private final double[] trialSpeeds;

    /** @param present how many of the cars, from the front, are already on the road */
    ApproachTraffic(Approach approach, IntersectionGeometry geometry, List<Car> cars, int present) {
        this.approach = approach;
        inbound = geometry.lane(approach, Flow.INBOUND, 0);
        outbound = geometry.lane(opposite(approach), Flow.OUTBOUND, 0);
        stopLine = -geometry.stopLineDistance();
        stopAt = stopAt(geometry);
        junctionEnd = Math.max(geometry.inboundWidth(), geometry.outboundWidth());
        this.cars = List.copyOf(cars);
        entered = present;
        trialFronts = new double[cars.size()];
        trialSpeeds = new double[cars.size()];
    }

    private static Approach opposite(Approach approach) {
        Approach[] all = Approach.values(); // listed clockwise
        return all[(approach.ordinal() + all.length / 2) % all.length];
    }

    /** Where the front of the first waiting car stands. */
    static double stopAt(IntersectionGeometry geometry) {
        return -geometry.stopLineDistance() - STOP_MARGIN;
    }

    /**
     * The highest speed that leaves the headway and the braking distance free before an obstacle, which
     * may itself be moving and need a braking distance to stop.
     */
    private static double safeSpeed(double distance, double obstacleSpeed, double headway) {
        double reaction = BRAKING * headway;
        double room = 2 * BRAKING * distance + obstacleSpeed * obstacleSpeed;
        return Math.max(0, Math.sqrt(Math.max(0, reaction * reaction + room)) - reaction);
    }

    /** The highest speed behind another car whose rear is at the given position. */
    static double followingSpeed(double front, double leaderRear, double leaderSpeed) {
        return safeSpeed(leaderRear - STANDING_GAP - front, leaderSpeed, HEADWAY);
    }

    private static double nextSpeed(Car car, double speed, double limit) {
        return limit < (speed == 0 ? MOVING_OFF : CREEP) ? 0 : Math.min(car.accelerated(speed), limit);
    }

    /** Moves everything on by one step from the given time. The signal is the one at that time. */
    void step(double now, SignalStatus signal) {
        while (first < entered && cars.get(first).front - cars.get(first).length > EXIT) first++;
        admit(now);
        boolean green = signal.aspect(approach) == SignalAspect.GREEN;
        // From the front, so that each car already sees what the one ahead does in this step.
        for (int i = first; i < entered; i++) {
            Car car = cars.get(i);
            double limit = followingLimit(i);
            if (!car.going) {
                double stopping = safeSpeed(stopAt - car.front, 0, STOP_HEADWAY);
                // Decided once, at the last moment from which the car could still stop.
                if (green && !car.holding && nextSpeed(car, car.speed, limit) > stopping) {
                    car.going = clearsInTime(i, limit, now, signal.phase());
                    car.holding = !car.going;
                }
                if (!green || car.holding) limit = Math.min(limit, stopping);
            }
            move(car, nextSpeed(car, car.speed, limit));
        }
    }

    private static void move(Car car, double speed) {
        car.braking = speed <= car.speed
                && (speed < VISIBLE_SLOWNESS || car.speed - speed > VISIBLE_BRAKING * STEP);
        car.previousFront = car.front;
        car.front += speed * STEP;
        car.speed = speed;
    }

    private void admit(double now) {
        if (entered == cars.size() || cars.get(entered).arrival > now) return;
        Car car = cars.get(entered);
        car.place(ENTRY, 0);
        if (entered > first) {
            Car leader = cars.get(entered - 1);
            if (leader.front - leader.length - STANDING_GAP < ENTRY) return;
        }
        double limit = followingLimit(entered);
        if (limit < MIN_ENTRY_SPEED) return;
        car.place(ENTRY, Math.min(car.topSpeed, limit));
        entered++;
    }

    private double followingLimit(int index) {
        if (index == first) return Double.POSITIVE_INFINITY;
        Car leader = cars.get(index - 1);
        return followingSpeed(cars.get(index).front, leader.front - leader.length, leader.speed);
    }

    /**
     * Plays the lane forward until the car has left the junction. The cars ahead have already made the
     * current step and are all past their own decision, so this is what will really happen.
     */
    private boolean clearsInTime(int index, double limit, double now, PhaseInterval phase) {
        int last = index - first;
        for (int i = 0; i <= last; i++) {
            trialFronts[i] = cars.get(first + i).front;
            trialSpeeds[i] = cars.get(first + i).speed;
        }
        Car car = cars.get(index);
        trialSpeeds[last] = nextSpeed(car, car.speed, limit);
        trialFronts[last] += trialSpeeds[last] * STEP;
        for (double time = now + STEP; time <= phase.clearanceEnd(); time += STEP) {
            if (trialFronts[last] <= stopLine && time >= phase.greenEnd()) return false;
            if (trialFronts[last] - car.length >= junctionEnd) return true;
            for (int i = 0; i <= last; i++) trialStep(i);
        }
        return false;
    }

    private void trialStep(int i) {
        double limit = i == 0 ? Double.POSITIVE_INFINITY : followingSpeed(trialFronts[i],
                trialFronts[i - 1] - cars.get(first + i - 1).length, trialSpeeds[i - 1]);
        trialSpeeds[i] = nextSpeed(cars.get(first + i), trialSpeeds[i], limit);
        trialFronts[i] += trialSpeeds[i] * STEP;
    }

    /**
     * Adds the cars on the road, front to back.
     *
     * @param part how far to go from the last step but one (0) to the last step (1)
     */
    void addVehicles(List<Vehicle> vehicles, double part) {
        for (int i = first; i < entered; i++) {
            Car car = cars.get(i);
            double front = car.front - (1 - part) * (car.front - car.previousFront);
            vehicles.add(new Vehicle(car.id, approach, front, car.speed, car.length, car.width,
                    pointAt(front - car.length / 2), inbound.heading(), car.braking, car.variant));
        }
    }

    /** Straight on, the outbound lane of the opposite arm continues the inbound one. */
    private Point pointAt(double position) {
        return position <= 0 ? inbound.centreAt(-position) : outbound.centreAt(position);
    }
}
