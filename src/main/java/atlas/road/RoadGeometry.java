package atlas.road;

import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.IntersectionGeometry.Segment;
import atlas.road.Lane.Flow;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Where everything in a {@link RoadLayout} is, in metres. The centre lines of all arms meet at the
 * origin. Unlike in {@link IntersectionGeometry}, every arm has its own measurements.
 *
 * <p>This works for a layout with problems too, so that it can be drawn while it is being edited.
 */
public final class RoadGeometry {
    private static final double CROSSWALK_DEPTH = 3;
    private static final double STOP_LINE_GAP = 1;

    /**
     * The measurements of one arm. Distances are from the intersection centre.
     *
     * @param inboundWidth from the centre line to the curb beside arriving traffic
     * @param outboundWidth from the centre line to the curb beside leaving traffic
     * @param crosswalkNear where both corner curves have ended and the crosswalk begins. A vehicle leaving
     *     on this arm is out of the way of other traffic once its rear is past this.
     */
    public record Arm(double inboundWidth, double outboundWidth, double crosswalkNear,
            double crosswalkFar, double stopLineDistance) {
        public double roadWidth() {
            return inboundWidth + outboundWidth;
        }
    }

    private final RoadLayout layout;
    private final Map<Approach, Arm> arms = new EnumMap<>(Approach.class);

    public RoadGeometry(RoadLayout layout) {
        this.layout = Objects.requireNonNull(layout, "layout");
        for (Approach approach : Approach.values()) {
            // Beside the inbound lanes is the arm to the right, and beside the outbound lanes the left one.
            double curbs = Math.max(width(Turn.RIGHT.exit(approach), Flow.OUTBOUND),
                    width(Turn.LEFT.exit(approach), Flow.INBOUND));
            double near = curbs + layout.cornerRadius();
            double far = near + CROSSWALK_DEPTH;
            arms.put(approach, new Arm(width(approach, Flow.INBOUND), width(approach, Flow.OUTBOUND),
                    near, far, far + STOP_LINE_GAP));
        }
    }

    private double width(Approach approach, Flow flow) {
        return laneCount(approach, flow) * layout.laneWidth();
    }

    private int laneCount(Approach approach, Flow flow) {
        ArmLayout arm = layout.arm(Objects.requireNonNull(approach, "approach"));
        return Objects.requireNonNull(flow, "flow") == Flow.INBOUND ? arm.inboundLanes() : arm.outboundLanes();
    }

    public RoadLayout layout() {
        return layout;
    }

    public Arm arm(Approach approach) {
        return arms.get(Objects.requireNonNull(approach, "approach"));
    }

    /** All lanes of an arm: inbound then outbound, each from the centre line out. Unmodifiable. */
    public List<Lane> lanes(Approach approach) {
        return Stream.of(Flow.values()).flatMap(flow -> IntStream.range(0, laneCount(approach, flow))
                .mapToObj(index -> new Lane(approach, flow, index, layout.laneWidth()))).toList();
    }

    public Lane lane(Approach approach, Flow flow, int index) {
        if (index >= laneCount(approach, flow))
            throw new IllegalArgumentException("No " + flow + " lane " + index + " on " + approach);
        return new Lane(approach, flow, index, layout.laneWidth());
    }

    /** The crosswalk over an arm, spanning the road from curb to curb. */
    public Rect crosswalk(Approach approach) {
        Arm arm = arm(approach);
        Point a = approach.pointAt(arm.crosswalkNear(), arm.inboundWidth());
        Point b = approach.pointAt(arm.crosswalkFar(), -arm.outboundWidth());
        return new Rect(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()),
                Math.max(a.x(), b.x()), Math.max(a.y(), b.y()));
    }

    /** The stop line of an arm, from the road's centre line to the inbound curb. */
    public Segment stopLine(Approach approach) {
        Arm arm = arm(approach);
        return new Segment(approach.pointAt(arm.stopLineDistance(), 0),
                approach.pointAt(arm.stopLineDistance(), arm.inboundWidth()));
    }

    /**
     * The corner to the right of traffic arriving on an arm, such as north-west for NORTH. It starts beside
     * this arm's inbound lanes and ends beside the outbound lanes of the arm to the right.
     */
    public Corner corner(Approach approach) {
        double radius = layout.cornerRadius();
        double inboundCurb = arm(approach).inboundWidth();
        double outboundCurb = arm(Turn.RIGHT.exit(approach)).outboundWidth();
        return new Corner(approach.pointAt(outboundCurb + radius, inboundCurb + radius), radius,
                approach.pointAt(outboundCurb + radius, inboundCurb),
                approach.pointAt(outboundCurb, inboundCurb + radius));
    }

    /**
     * The path between any two lanes that exist, whether or not the layout permits the connection.
     *
     * @throws IllegalArgumentException if one of the lanes does not exist
     */
    public ConnectionPath path(Connection connection) {
        return new ConnectionPath(this, connection);
    }

    /** The paths of all permitted connections, without those that lack an outbound lane. Unmodifiable. */
    public List<ConnectionPath> paths() {
        return layout.connections().stream().filter(layout::hasLanesFor).map(this::path).toList();
    }
}
