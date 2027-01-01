package atlas.simulation;

import atlas.road.Approach;
import atlas.road.ConnectionPath;
import atlas.road.ConnectionPath.Pose;
import atlas.road.Movement;
import atlas.simulation.DemandSchedule.Trip;

/** The moving state of a vehicle of any type that follows one path from its inbound to its outbound lane. */
final class ScenarioCar extends Car {
    /** In metres per second squared, sideways in a turn. */
    private static final double CORNERING = 2.5;
    /** For slowing down early before a turn. */
    private static final double EASY_BRAKING = 2;

    final ConnectionPath path;
    private final VehicleType type;

    /** Its rear has left the junction, so it no longer holds anyone up there. */
    boolean cleared;
    /** The speed chosen for the current step, before anyone has moved. */
    double chosenSpeed;
    /** For how many steps without a break it has been slow enough to count as queued. */
    int slowSteps;

    ScenarioCar(Trip trip, ConnectionPath path) {
        super(trip.id(), trip.arrival(), trip.type().length(), trip.type().width(), trip.topSpeed(),
                trip.acceleration(), trip.variant());
        type = trip.type();
        this.path = path;
    }

    Movement movement() {
        return path.connection().movement();
    }

    Approach approach() {
        return movement().approach();
    }

    int lane() {
        return path.connection().lane();
    }

    /** Where the front stops if it has to wait. */
    double stopAt() {
        return path.stopLinePosition() - ApproachTraffic.STOP_MARGIN;
    }

    boolean pastStopLine() {
        return front > path.stopLinePosition();
    }

    /** Whether the sensors of its inbound lane can see it. */
    boolean detected() {
        double distance = path.stopLinePosition() - front;
        return distance >= 0 && distance <= SpeedSensors.RANGE;
    }

    /** Whether it has been at most as fast as a queue moves for long enough. */
    boolean queued() {
        return slowSteps >= LaneQueue.LEAST_STEPS;
    }

    /** Counts the step that it has just moved. */
    void timeQueueing() {
        slowSteps = speed <= LaneQueue.MOST_SPEED ? slowSteps + 1 : 0;
    }

    /** Distances from the intersection centre along the exit arm. */
    double exitFront() {
        return path.exitDistance(front);
    }

    double exitRear() {
        return path.exitDistance(rear());
    }

    /** The highest speed for the bend, or from which it can still slow down for it. */
    double turningLimit() {
        return turningLimit(front);
    }

    private double turningLimit(double front) {
        if (Double.isInfinite(path.minRadius()) || front - length / 2 > path.bendEnd())
            return Double.POSITIVE_INFINITY;
        double before = Math.max(0, path.bendStart() - front);
        return Math.sqrt(CORNERING * path.minRadius() + 2 * EASY_BRAKING * before);
    }

    /**
     * How many steps it would take to leave the simulated road if it was alone and always had green. It
     * drives by the same rules as in the traffic. Its real state is neither used nor changed.
     */
    long unimpededSteps(double front, double speed) {
        long steps = 0;
        for (; path.exitDistance(front - length) <= ApproachTraffic.EXIT; steps++) {
            speed = ApproachTraffic.nextSpeed(this, speed, turningLimit(front));
            front += speed * ApproachTraffic.STEP;
        }
        return steps;
    }

    VehicleType type() {
        return type;
    }

    /** @param part how far to go from the last step but one (0) to the last step (1) */
    Vehicle vehicle(double part) {
        double at = front - (1 - part) * (front - previousFront);
        Pose pose = path.poseAt(at - length / 2, type.wheelbase());
        return new Vehicle(id, type, approach(), at, speed, length, width, pose.centre(), pose.heading(),
                braking, variant);
    }
}
