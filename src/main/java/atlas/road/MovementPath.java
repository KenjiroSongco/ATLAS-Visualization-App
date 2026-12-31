package atlas.road;

/**
 * The line that the middle of a vehicle follows from an inbound lane, through the intersection and along
 * the outbound lane with the same index. Turns are quarter circles that meet both lane centrelines
 * without a corner, so the heading never jumps.
 *
 * <p>A position is a distance in metres along the path. As on a straight road it is 0 at the
 * intersection centre and negative before it, so the stop line has the same position on every path.
 */
public final class MovementPath {
    private final Movement movement;
    private final int lane;
    /** Of the inbound lane's centreline from the road's centre line. */
    private final double offset;
    /** 1 for a right turn and -1 for a left turn. */
    private final int side;
    private final double radius;
    private final double curveStart;
    private final double curveEnd;
    private final double exitShift;

    /** @throws IllegalArgumentException if the movement may not be made from that lane */
    public MovementPath(IntersectionGeometry geometry, Movement movement, int lane) {
        if (geometry.inboundLanes() != geometry.outboundLanes())
            throw new IllegalArgumentException("Paths need as many outbound as inbound lanes");
        if (lane < 0 || lane >= geometry.inboundLanes()
                || !movement.turn().allowedFrom(lane, geometry.inboundLanes()))
            throw new IllegalArgumentException(movement + " is not possible from lane " + lane);
        this.movement = movement;
        this.lane = lane;
        offset = (lane + 0.5) * geometry.laneWidth();
        if (movement.turn() == Turn.STRAIGHT) {
            side = 0;
            radius = Double.POSITIVE_INFINITY;
            curveStart = Double.POSITIVE_INFINITY;
            curveEnd = Double.POSITIVE_INFINITY;
            exitShift = 0;
            return;
        }
        boolean right = movement.turn() == Turn.RIGHT;
        side = right ? 1 : -1;
        // A right turn runs parallel to the curb. A left turn starts at the stop line, which makes it
        // wide enough for the opposing left turn to pass in front of it.
        double from = right ? geometry.outboundWidth() + geometry.cornerRadius() : geometry.stopLineDistance();
        radius = from - side * offset;
        curveStart = -from;
        curveEnd = curveStart + radius * Math.PI / 2;
        exitShift = from - curveEnd;
    }

    public Movement movement() {
        return movement;
    }

    /** The index of both the inbound and the outbound lane. */
    public int lane() {
        return lane;
    }

    /** The radius of the turn, or infinity for a path straight on. */
    public double radius() {
        return radius;
    }

    /** The position where the turn begins, or infinity for a path straight on. */
    public double curveStart() {
        return curveStart;
    }

    public double curveEnd() {
        return curveEnd;
    }

    /**
     * A position as a distance from the intersection centre along the exit arm. Before the exit lane is
     * reached this is negative or too small to be a real place on it, but differences are still
     * distances along the path.
     */
    public double exitDistance(double position) {
        return position + exitShift;
    }

    public Point pointAt(double position) {
        Approach approach = movement.approach();
        if (position <= curveStart) return approach.pointAt(-position, offset);
        double centre = offset + side * radius;
        if (position >= curveEnd)
            return approach.pointAt(-curveStart - radius, centre + side * (position - curveEnd));
        double angle = (position - curveStart) / radius;
        return approach.pointAt(-curveStart - radius * Math.sin(angle),
                centre - side * radius * Math.cos(angle));
    }

    /** The unit direction of travel. */
    public Point headingAt(double position) {
        Approach approach = movement.approach();
        if (position <= curveStart) return approach.pointAt(-1, 0);
        if (position >= curveEnd) return approach.pointAt(0, side);
        double angle = (position - curveStart) / radius;
        return approach.pointAt(-Math.cos(angle), side * Math.sin(angle));
    }
}
