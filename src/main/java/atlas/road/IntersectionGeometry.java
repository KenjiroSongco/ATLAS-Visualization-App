package atlas.road;

import atlas.road.Lane.Flow;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * A perpendicular four-way intersection whose arms all have the same layout. Lengths are in metres,
 * and distances are measured from the intersection centre.
 *
 * @param inboundLanes arriving lanes on each arm
 * @param outboundLanes leaving lanes on each arm
 * @param cornerRadius radius of the curb where two arms meet
 * @param crosswalkNear distance to the crosswalk edge closest to the centre
 * @param crosswalkFar distance to the crosswalk edge furthest from the centre
 * @param stopLineDistance distance to the stop line, which has no thickness here
 */
public record IntersectionGeometry(int inboundLanes, int outboundLanes, double laneWidth,
        double cornerRadius, double crosswalkNear, double crosswalkFar, double stopLineDistance) {
    private static final double TOLERANCE = 1e-9;

    /** A straight line between two points. */
    public record Segment(Point start, Point end) {
        public double length() {
            return Math.hypot(end.x() - start.x(), end.y() - start.y());
        }
    }

    /** An area with sides parallel to the axes. */
    public record Rect(double minX, double minY, double maxX, double maxY) {
        public double width() {
            return maxX - minX;
        }

        public double height() {
            return maxY - minY;
        }
    }

    /**
     * A quarter-circle curb.
     *
     * @param centre the centre of the circle, which is off the road
     * @param start where the curve meets the straight curb beside this arm's inbound lanes
     * @param end where it meets the curb beside the neighbouring arm's outbound lanes
     */
    public record Corner(Point centre, double radius, Point start, Point end) {}

    public IntersectionGeometry {
        if (inboundLanes < 1 || outboundLanes < 1)
            throw new IllegalArgumentException("Each arm needs an inbound and an outbound lane: " +
                    inboundLanes + ", " + outboundLanes);
        requirePositive(laneWidth, "Lane width");
        requirePositive(cornerRadius, "Corner radius");
        requirePositive(crosswalkNear, "Crosswalk near distance");
        requirePositive(crosswalkFar, "Crosswalk far distance");
        requirePositive(stopLineDistance, "Stop line distance");
        double curveEnd = Math.max(inboundLanes, outboundLanes) * laneWidth + cornerRadius;
        if (crosswalkNear < curveEnd - TOLERANCE)
            throw new IllegalArgumentException("Crosswalk at " + crosswalkNear +
                    " overlaps the corner curve, which ends at " + curveEnd);
        if (crosswalkFar <= crosswalkNear || stopLineDistance <= crosswalkFar)
            throw new IllegalArgumentException("Moving away from the centre, the order must be " +
                    "crosswalk near edge, crosswalk far edge, stop line");
    }

    private static void requirePositive(double length, String name) {
        if (!Double.isFinite(length) || length <= 0)
            throw new IllegalArgumentException(name + " must be positive: " + length);
    }

    public double inboundWidth() {
        return inboundLanes * laneWidth;
    }

    public double outboundWidth() {
        return outboundLanes * laneWidth;
    }

    public double roadWidth() {
        return inboundWidth() + outboundWidth();
    }

    /** All lanes of an arm: inbound then outbound, each from the centre line out. Unmodifiable. */
    public List<Lane> lanes(Approach approach) {
        return Stream.of(Flow.values()).flatMap(flow -> IntStream.range(0, laneCount(flow))
                .mapToObj(index -> new Lane(approach, flow, index, laneWidth))).toList();
    }

    public Lane lane(Approach approach, Flow flow, int index) {
        if (index >= laneCount(flow))
            throw new IllegalArgumentException("No " + flow + " lane " + index);
        return new Lane(approach, flow, index, laneWidth);
    }

    private int laneCount(Flow flow) {
        return Objects.requireNonNull(flow, "flow") == Flow.INBOUND ? inboundLanes : outboundLanes;
    }

    /** The crosswalk over an arm, spanning the road from curb to curb. */
    public Rect crosswalk(Approach approach) {
        Point a = approach.pointAt(crosswalkNear, inboundWidth());
        Point b = approach.pointAt(crosswalkFar, -outboundWidth());
        return new Rect(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()),
                Math.max(a.x(), b.x()), Math.max(a.y(), b.y()));
    }

    /** The stop line of an arm, from the road's centre line to the inbound curb. */
    public Segment stopLine(Approach approach) {
        return new Segment(approach.pointAt(stopLineDistance, 0),
                approach.pointAt(stopLineDistance, inboundWidth()));
    }

    /** The corner to the right of traffic arriving on an arm, such as north-west for NORTH. */
    public Corner corner(Approach approach) {
        double straightFrom = outboundWidth() + cornerRadius;
        double centreOffset = inboundWidth() + cornerRadius;
        return new Corner(approach.pointAt(straightFrom, centreOffset), cornerRadius,
                approach.pointAt(straightFrom, inboundWidth()),
                approach.pointAt(outboundWidth(), centreOffset));
    }
}
