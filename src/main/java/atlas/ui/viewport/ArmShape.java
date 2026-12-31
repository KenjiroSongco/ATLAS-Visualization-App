package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.IntersectionGeometry.Segment;
import atlas.road.RoadGeometry;
import atlas.road.Turn;
import java.util.List;
import java.util.stream.Stream;

/**
 * What the painters need to know about one arm, in metres. It hides whether all arms are alike, as in
 * the demonstrations, or each has its own lanes, so that both look the same.
 *
 * @param corner the one to the right of arriving traffic
 * @param rightCurb distance from the centre to the curb of the arm on that side
 * @param leftCurb the same for the arm on the other side
 */
record ArmShape(Approach approach, double laneWidth, int inboundLanes, int outboundLanes,
        double stopLineDistance, Rect crosswalk, Segment stopLine, Corner corner,
        double rightCurb, double leftCurb) {

    /** One for each approach, in their order. */
    static List<ArmShape> of(IntersectionGeometry geometry) {
        return Stream.of(Approach.values()).map(approach -> new ArmShape(approach, geometry.laneWidth(),
                geometry.inboundLanes(), geometry.outboundLanes(), geometry.stopLineDistance(),
                geometry.crosswalk(approach), geometry.stopLine(approach), geometry.corner(approach),
                geometry.outboundWidth(), geometry.inboundWidth())).toList();
    }

    /** One for each approach, in their order. */
    static List<ArmShape> of(RoadGeometry geometry) {
        return Stream.of(Approach.values()).map(approach -> new ArmShape(approach,
                geometry.layout().laneWidth(), geometry.layout().arm(approach).inboundLanes(),
                geometry.layout().arm(approach).outboundLanes(), geometry.arm(approach).stopLineDistance(),
                geometry.crosswalk(approach), geometry.stopLine(approach), geometry.corner(approach),
                // Beside the inbound lanes is where traffic leaves on the right arm, and so on.
                geometry.arm(Turn.RIGHT.exit(approach)).outboundWidth(),
                geometry.arm(Turn.LEFT.exit(approach)).inboundWidth())).toList();
    }

    double inboundWidth() {
        return inboundLanes * laneWidth;
    }

    double outboundWidth() {
        return outboundLanes * laneWidth;
    }
}
