package atlas.road;

import atlas.road.RoadGeometry.Arm;
import java.util.ArrayList;
import java.util.List;

/**
 * The line that a vehicle follows along the middle of an inbound lane, through the intersection and along
 * the middle of any outbound lane. It is made of straight lines and circular arcs that meet without a
 * corner. Turns have one arc. Going straight on to a lane that is not in line with the inbound lane takes
 * two arcs that bend opposite ways.
 *
 * <p>Positions work as in {@link MovementPath}: they are distances in metres along the path, and before
 * the bend they are minus the distance from the intersection centre. The path has no ends, so a long
 * vehicle can have its front and its rear on different parts of it.
 */
public final class ConnectionPath {
    private static final double TOLERANCE = 1e-9;
    private static final double SAMPLE_SPACING = 0.25;

    /** Where the middle of a vehicle is and the unit direction in which it points. */
    public record Pose(Point centre, Point heading) {}

    /**
     * A part of the path that bends evenly, seen by the arriving driver.
     *
     * @param from the position where it starts
     * @param ahead of the intersection centre at its start, negative before the centre
     * @param right of the centre line at its start
     * @param angle of the heading at its start, clockwise in radians
     * @param curvature 1 / radius, positive to the right, or 0 for a straight line
     */
    private record Piece(double from, double ahead, double right, double angle, double curvature) {
        double angleAt(double position) {
            return angle + curvature * (position - from);
        }

        double aheadAt(double position) {
            return curvature == 0 ? ahead + Math.cos(angle) * (position - from)
                    : ahead + (Math.sin(angleAt(position)) - Math.sin(angle)) / curvature;
        }

        double rightAt(double position) {
            return curvature == 0 ? right + Math.sin(angle) * (position - from)
                    : right - (Math.cos(angleAt(position)) - Math.cos(angle)) / curvature;
        }

        /** Another piece that carries on from a position on this one. */
        Piece then(double position, double nextCurvature) {
            return new Piece(position, aheadAt(position), rightAt(position), angleAt(position), nextCurvature);
        }
    }

    private final Connection connection;
    private final Approach approach;
    private final List<Piece> pieces = new ArrayList<>();
    private final double minRadius;
    private final double bendStart;
    private final double bendEnd;
    private final double exitShift;
    private final double stopLinePosition;
    private final double clearPosition;

    ConnectionPath(RoadGeometry geometry, Connection connection) {
        RoadLayout layout = geometry.layout();
        if (!layout.hasLanesFor(connection))
            throw new IllegalArgumentException("The road lacks a lane for " + connection);
        this.connection = connection;
        Movement movement = connection.movement();
        approach = movement.approach();
        Arm entry = geometry.arm(approach);
        Arm exit = geometry.arm(movement.exit());
        double corner = layout.cornerRadius();
        // Of the lanes' centrelines from the centre lines of their roads.
        double in = (connection.lane() + 0.5) * layout.laneWidth();
        double out = (connection.target() + 0.5) * layout.laneWidth();
        pieces.add(new Piece(0, 0, in, 0, 0));

        double exitDistanceAtEnd;
        switch (movement.turn()) {
            case RIGHT -> {
                // Between lanes that are equally far from the curb, this is parallel to the curb.
                minRadius = corner + Math.min(entry.inboundWidth() - in, exit.outboundWidth() - out);
                bendStart = -(out + minRadius);
                bendEnd = bend(bendStart, 1 / minRadius, minRadius * Math.PI / 2);
                exitDistanceAtEnd = in + minRadius;
            }
            case LEFT -> {
                // As wide as fits between the stop lines, so that opposing left turns can pass in front of
                // each other, but not over the corner that the turn goes around.
                double inside = layout.laneWidth() * (1 + Math.min(connection.lane(), connection.target()));
                minRadius = Math.min(widestAround(corner, inside, entry.outboundWidth() + in,
                                exit.inboundWidth() + out),
                        Math.min(entry.stopLineDistance() + out, exit.stopLineDistance() + in));
                bendStart = out - minRadius;
                bendEnd = bend(bendStart, -1 / minRadius, minRadius * Math.PI / 2);
                exitDistanceAtEnd = minRadius - in;
            }
            case STRAIGHT -> {
                double shift = out - in;
                if (Math.abs(shift) < TOLERANCE) {
                    minRadius = Double.POSITIVE_INFINITY;
                    bendStart = 0;
                    bendEnd = 0;
                    exitDistanceAtEnd = 0;
                } else {
                    // Only where there is no curb on the right, as the lane opposite may be beyond it.
                    Arm right = geometry.arm(Turn.RIGHT.exit(approach));
                    double before = right.outboundWidth() + corner;
                    double after = right.inboundWidth() + corner;
                    double angle = 2 * Math.atan(Math.abs(shift) / (before + after));
                    minRadius = (before + after) / (2 * Math.sin(angle));
                    double curvature = Math.signum(shift) / minRadius;
                    bendStart = -before;
                    bendEnd = bend(bend(bendStart, curvature, minRadius * angle), -curvature, minRadius * angle);
                    exitDistanceAtEnd = after;
                }
            }
            default -> throw new AssertionError(movement.turn());
        }
        if (bendEnd > bendStart) pieces.add(pieces.getLast().then(bendEnd, 0));
        exitShift = exitDistanceAtEnd - bendEnd;
        stopLinePosition = -entry.stopLineDistance();
        clearPosition = exit.crosswalkNear() - exitShift;
    }

    /** Adds an arc and returns the position where it ends. */
    private double bend(double from, double curvature, double length) {
        pieces.add(pieces.getLast().then(from, curvature));
        return from + length;
    }

    /**
     * The radius of the widest quarter circle around a corner that keeps its distance from the curb.
     *
     * @param inside the distance to keep
     * @param entry distance between the path before the turn and the curb that the corner starts from
     * @param exit distance between the path after the turn and the curb that the corner leads to
     */
    private static double widestAround(double corner, double inside, double entry, double exit) {
        // The circle of radius r has its centre r from both straight lines, and passes the centre of the
        // corner at a distance of exactly corner + inside.
        double spareEntry = entry - inside;
        double spareExit = exit - inside;
        return corner + inside + spareEntry + spareExit + Math.sqrt(2 * spareEntry * spareExit);
    }

    public Connection connection() {
        return connection;
    }

    /** The radius of the tightest bend, or infinity for a straight line. */
    public double minRadius() {
        return minRadius;
    }

    /** The position where the path leaves the inbound lane's centreline. 0 for a straight line. */
    public double bendStart() {
        return bendStart;
    }

    /** The position from which it follows the outbound lane's centreline. 0 for a straight line. */
    public double bendEnd() {
        return bendEnd;
    }

    public double stopLinePosition() {
        return stopLinePosition;
    }

    /**
     * The position that a vehicle's rear has to pass to be out of the way of other traffic, whatever the
     * vehicle's length. This is the near edge of the crosswalk on the exit arm.
     */
    public double clearPosition() {
        return clearPosition;
    }

    /** A position as a distance from the intersection centre along the exit arm, once the bend is over. */
    public double exitDistance(double position) {
        return position + exitShift;
    }

    /** The reverse of {@link #exitDistance}. */
    public double positionAtExit(double distance) {
        return distance - exitShift;
    }

    private Piece pieceAt(double position) {
        for (int i = pieces.size() - 1; i > 0; i--)
            if (position >= pieces.get(i).from()) return pieces.get(i);
        return pieces.getFirst();
    }

    public Point pointAt(double position) {
        Piece piece = pieceAt(position);
        return approach.pointAt(-piece.aheadAt(position), piece.rightAt(position));
    }

    /** The unit direction of travel. */
    public Point headingAt(double position) {
        double angle = pieceAt(position).angleAt(position);
        return approach.pointAt(-Math.cos(angle), Math.sin(angle));
    }

    /**
     * How a rigid vehicle stands with the middles of both axles on the path. In a bend its middle is a
     * little inside the path, and more so the longer it is.
     *
     * @param position of the point halfway between the axles, measured along the path
     * @param wheelbase metres of path between the axles, or 0 to follow the path exactly
     */
    public Pose poseAt(double position, double wheelbase) {
        if (!Double.isFinite(wheelbase) || wheelbase < 0)
            throw new IllegalArgumentException("Wheelbase must not be negative: " + wheelbase);
        if (wheelbase < TOLERANCE) return new Pose(pointAt(position), headingAt(position));
        Point rear = pointAt(position - wheelbase / 2);
        Point front = pointAt(position + wheelbase / 2);
        double length = distance(rear, front);
        return new Pose(new Point((rear.x() + front.x()) / 2, (rear.y() + front.y()) / 2),
                new Point((front.x() - rear.x()) / length, (front.y() - rear.y()) / length));
    }

    /**
     * How close two paths come between the stop line and the place where vehicles are clear. Vehicles can
     * use both at once if this is more than their width, with some room to spare. Found by sampling, so
     * paths that cross give a small distance instead of 0.
     */
    public double closestDistance(ConnectionPath other) {
        List<Point> others = other.samples();
        double closest = Double.POSITIVE_INFINITY;
        for (Point a : samples())
            for (Point b : others) closest = Math.min(closest, distance(a, b));
        return closest;
    }

    private List<Point> samples() {
        List<Point> samples = new ArrayList<>();
        for (double at = stopLinePosition; at < clearPosition; at += SAMPLE_SPACING) samples.add(pointAt(at));
        samples.add(pointAt(clearPosition));
        return samples;
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(b.x() - a.x(), b.y() - a.y());
    }
}
