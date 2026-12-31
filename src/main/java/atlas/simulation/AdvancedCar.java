package atlas.simulation;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Movement;
import atlas.road.MovementPath;
import atlas.road.Point;
import atlas.road.Turn;
import java.util.Random;

/**
 * A car that has a lane, may change it before the stop line, and may turn. It follows the lane until it
 * is committed to enter the junction ("going"), and its {@link MovementPath} from then on.
 */
final class AdvancedCar extends Car {
    private static final int NONE = -1;

    final Approach approach;
    /** The position from which a driver in the wrong lane looks for a gap. */
    final double moveOverAt;
    private final IntersectionGeometry geometry;

    private Turn turn;
    private MovementPath path;
    /** The lane it is in or, during a lane change, the one it is moving to. */
    private int lane;
    private int changingFrom = NONE;
    private double changeStart;
    private double changeLength;

    /** Its rear has left the junction, so it no longer holds anyone up there. */
    boolean cleared;
    /** The speed chosen for the current step, before any car has moved. */
    double chosenSpeed;

    AdvancedCar(int id, double arrival, Random random, double leastTopSpeed, double mostTopSpeed,
            IntersectionGeometry geometry, Approach approach, int lane, Turn turn, double moveOverAt) {
        super(id, arrival, random, leastTopSpeed, mostTopSpeed);
        this.geometry = geometry;
        this.approach = approach;
        this.lane = lane;
        this.moveOverAt = moveOverAt;
        setTurn(turn);
    }

    private void setTurn(Turn turn) {
        this.turn = turn;
        int from = switch (turn) {
            case LEFT -> 0;
            case STRAIGHT -> lane;
            case RIGHT -> geometry.inboundLanes() - 1;
        };
        path = new MovementPath(geometry, new Movement(approach, turn), from);
    }

    Turn turn() {
        return turn;
    }

    Movement movement() {
        return path.movement();
    }

    /** From the lane its turn needs, which it may still have to reach. */
    MovementPath path() {
        return path;
    }

    int lane() {
        return lane;
    }

    boolean inWrongLane() {
        return !turn.allowedFrom(lane, geometry.inboundLanes());
    }

    /** One lane towards the lane its turn needs. */
    int nextLane() {
        return turn == Turn.LEFT ? lane - 1 : lane + 1;
    }

    /** A driver who found no gap in time goes straight on, which every lane allows. */
    void giveUpTurning() {
        setTurn(Turn.STRAIGHT);
    }

    boolean changingLane() {
        return changingFrom != NONE;
    }

    /** The lane it is leaving. It takes up both lanes until the change is done. */
    int changingFrom() {
        return changingFrom;
    }

    double changeLength() {
        return changeLength;
    }

    /** Moves over smoothly while the car drives on by the given distance. */
    void startLaneChange(double length) {
        int target = nextLane();
        changingFrom = lane;
        lane = target;
        changeStart = front;
        changeLength = length;
    }

    boolean laneChangeDone() {
        return changingLane() && front >= changeStart + changeLength;
    }

    void endLaneChange() {
        changingFrom = NONE;
    }

    /** Distances from the intersection centre along the exit arm, as in {@link MovementPath}. */
    double exitFront() {
        return path.exitDistance(front);
    }

    double exitRear() {
        return path.exitDistance(rear());
    }

    /** @param part how far to go from the last step but one (0) to the last step (1) */
    Vehicle vehicle(double part) {
        double at = front - (1 - part) * (front - previousFront);
        double middle = at - length / 2;
        return new Vehicle(id, approach, at, speed, length, width,
                going ? path.pointAt(middle) : approach.pointAt(-middle, offset(at)),
                going ? path.headingAt(middle) : heading(at), braking, variant);
    }

    private double laneOffset(int index) {
        return (index + 0.5) * geometry.laneWidth();
    }

    /** From 0 to 1 over the course of a lane change. */
    private double changed(double at) {
        return Math.clamp((at - changeStart) / changeLength, 0.0, 1.0);
    }

    /** Half a cosine wave from one lane's centreline to the other's, parallel to both at its ends. */
    private double offset(double at) {
        if (!changingLane()) return laneOffset(lane);
        double from = laneOffset(changingFrom);
        return from + (laneOffset(lane) - from) * (1 - Math.cos(Math.PI * changed(at))) / 2;
    }

    private Point heading(double at) {
        if (!changingLane()) return approach.pointAt(-1, 0);
        double slope = (laneOffset(lane) - laneOffset(changingFrom))
                * Math.PI / 2 * Math.sin(Math.PI * changed(at)) / changeLength;
        double norm = Math.hypot(1, slope);
        return approach.pointAt(-1 / norm, slope / norm);
    }
}
