package atlas.road;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.IntersectionGeometry.Segment;
import atlas.road.Lane.Flow;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Road layout in metres, with the origin at the centre, +x east and +y south. */
class IntersectionGeometryTest {
    private static final IntersectionGeometry STANDARD = StandardUrban.GEOMETRY;

    @Test void standardUrbanHasTheApprovedDimensions() {
        assertEquals(new IntersectionGeometry(2, 2, 3.5, 4, 11, 14, 15), STANDARD);
        assertEquals(7, STANDARD.inboundWidth());
        assertEquals(7, STANDARD.outboundWidth());
        assertEquals(14, STANDARD.roadWidth());
    }

    @ParameterizedTest
    @EnumSource(Approach.class)
    void everyArmHasTwoLanesEachWayFromTheCentreLineOut(Approach approach) {
        assertEquals(List.of(
                new Lane(approach, Flow.INBOUND, 0, 3.5), new Lane(approach, Flow.INBOUND, 1, 3.5),
                new Lane(approach, Flow.OUTBOUND, 0, 3.5), new Lane(approach, Flow.OUTBOUND, 1, 3.5)),
                STANDARD.lanes(approach));
        assertEquals(STANDARD.lanes(approach).get(1), STANDARD.lane(approach, Flow.INBOUND, 1));
    }

    @ParameterizedTest(name = "{0} crosswalk is ({1}, {2}) to ({3}, {4})")
    @CsvSource({
        "NORTH, -7, -14, 7, -11", "EAST, 11, -7, 14, 7",
        "SOUTH, -7, 11, 7, 14", "WEST, -14, -7, -11, 7"})
    void crosswalksSpanTheRoad(
            Approach approach, double minX, double minY, double maxX, double maxY) {
        Rect crosswalk = STANDARD.crosswalk(approach);
        assertEquals(new Rect(minX, minY, maxX, maxY), crosswalk);
        assertEquals(STANDARD.roadWidth(), Math.max(crosswalk.width(), crosswalk.height()));
        assertEquals(3, Math.min(crosswalk.width(), crosswalk.height()));
    }

    @ParameterizedTest(name = "{0} stop line is ({1}, {2}) to ({3}, {4})")
    @CsvSource({
        "NORTH, 0, -15, -7, -15", "EAST, 15, 0, 15, -7",
        "SOUTH, 0, 15, 7, 15", "WEST, -15, 0, -15, 7"})
    void stopLinesCrossOnlyTheInboundLanes(
            Approach approach, double startX, double startY, double endX, double endY) {
        Segment stopLine = STANDARD.stopLine(approach);
        assertEquals(new Segment(new Point(startX, startY), new Point(endX, endY)), stopLine);
        assertEquals(STANDARD.inboundWidth(), stopLine.length());
    }

    @ParameterizedTest(name = "{0} corner is centred on ({1}, {2})")
    @CsvSource({
        "NORTH, -11, -11, -7, -11, -11, -7", "EAST, 11, -11, 11, -7, 7, -11",
        "SOUTH, 11, 11, 7, 11, 11, 7", "WEST, -11, 11, -11, 7, -7, 11"})
    void cornersJoinTheCurbsOfNeighbouringArms(Approach approach, double centreX, double centreY,
            double startX, double startY, double endX, double endY) {
        Corner corner = STANDARD.corner(approach);
        assertEquals(new Corner(new Point(centreX, centreY), 4,
                new Point(startX, startY), new Point(endX, endY)), corner);
        assertEquals(4, new Segment(corner.centre(), corner.start()).length());
        assertEquals(4, new Segment(corner.centre(), corner.end()).length());
    }

    /** A vehicle arriving on any arm meets the stop line, the crosswalk, then the corner curve. */
    @ParameterizedTest
    @EnumSource(Approach.class)
    void inboundTrafficMeetsTheMarkingsInOrder(Approach approach) {
        Rect crosswalk = STANDARD.crosswalk(approach);
        Point outward = approach.outward();
        double stop = along(outward, STANDARD.stopLine(approach).start());
        double a = along(outward, new Point(crosswalk.minX(), crosswalk.minY()));
        double b = along(outward, new Point(crosswalk.maxX(), crosswalk.maxY()));
        double curve = along(outward, STANDARD.corner(approach).start());
        assertTrue(stop > Math.max(a, b));
        assertTrue(Math.max(a, b) > Math.min(a, b));
        assertTrue(Math.min(a, b) >= curve);
        assertTrue(curve > STANDARD.roadWidth() / 2);
    }

    private static double along(Point direction, Point point) {
        return direction.x() * point.x() + direction.y() * point.y();
    }

    @ParameterizedTest(name = "{0} turned a quarter clockwise is {1}")
    @CsvSource({"NORTH, EAST", "EAST, SOUTH", "SOUTH, WEST", "WEST, NORTH"})
    void allArmsAreTheSameShape(Approach from, Approach to) {
        for (int i = 0; i < STANDARD.lanes(from).size(); i++) {
            Lane lane = STANDARD.lanes(from).get(i);
            Lane turnedLane = STANDARD.lanes(to).get(i);
            assertEquals(turned(lane.centreAt(30)), turnedLane.centreAt(30));
            assertEquals(turned(lane.heading()), turnedLane.heading());
        }
        Rect crosswalk = STANDARD.crosswalk(from);
        assertEquals(new Rect(-crosswalk.maxY(), crosswalk.minX(), -crosswalk.minY(), crosswalk.maxX()),
                STANDARD.crosswalk(to));
        Segment stopLine = STANDARD.stopLine(from);
        assertEquals(new Segment(turned(stopLine.start()), turned(stopLine.end())), STANDARD.stopLine(to));
        Corner corner = STANDARD.corner(from);
        assertEquals(new Corner(turned(corner.centre()), corner.radius(),
                turned(corner.start()), turned(corner.end())), STANDARD.corner(to));
    }

    private static Point turned(Point point) {
        return new Point(-point.y(), point.x());
    }

    /** Going straight on needs no change of lane. */
    @ParameterizedTest
    @CsvSource({"NORTH, SOUTH", "EAST, WEST", "SOUTH, NORTH", "WEST, EAST"})
    void inboundLanesLineUpWithTheOutboundLanesOpposite(Approach from, Approach opposite) {
        for (int i = 0; i < STANDARD.inboundLanes(); i++) {
            Lane in = STANDARD.lane(from, Flow.INBOUND, i);
            Lane out = STANDARD.lane(opposite, Flow.OUTBOUND, i);
            assertEquals(in.heading(), out.heading());
            assertEquals(in.centreAt(0), out.centreAt(0));
        }
    }

    @Test void oneLaneEachWayNeedsOnlyDifferentNumbers() {
        var narrow = new IntersectionGeometry(1, 1, 3.5, 4, 11, 14, 15);
        assertEquals(7, narrow.roadWidth());
        assertEquals(2, narrow.lanes(Approach.NORTH).size());
        assertEquals(new Rect(-3.5, -14, 3.5, -11), narrow.crosswalk(Approach.NORTH));
        assertEquals(new Segment(new Point(0, -15), new Point(-3.5, -15)),
                narrow.stopLine(Approach.NORTH));
        assertEquals(new Point(-7.5, -7.5), narrow.corner(Approach.NORTH).centre());
    }

    @Test void inboundAndOutboundLaneCountsMayDiffer() {
        var uneven = new IntersectionGeometry(1, 2, 3.5, 4, 11, 14, 15);
        assertEquals(10.5, uneven.roadWidth());
        assertEquals(3, uneven.lanes(Approach.NORTH).size());
        assertEquals(new Rect(-3.5, -14, 7, -11), uneven.crosswalk(Approach.NORTH));
        assertEquals(new Corner(new Point(-7.5, -11), 4, new Point(-3.5, -11), new Point(-7.5, -7)),
                uneven.corner(Approach.NORTH));
    }

    @ParameterizedTest(name = "{7}")
    @CsvSource({
        "0, 2, 3.5, 4, 11, 14, 15, no inbound lane",
        "2, 0, 3.5, 4, 11, 14, 15, no outbound lane",
        "-1, 2, 3.5, 4, 11, 14, 15, negative lane count",
        "2, 2, 0, 4, 11, 14, 15, zero lane width",
        "2, 2, NaN, 4, 11, 14, 15, lane width not a number",
        "2, 2, 3.5, -4, 11, 14, 15, negative corner radius",
        "2, 2, 3.5, 4, NaN, 14, 15, crosswalk not a number",
        "2, 2, 3.5, 4, 11, 14, Infinity, infinite stop line distance",
        "2, 2, 3.5, 4, 10.9, 14, 15, crosswalk on the corner curve",
        "1, 3, 3.5, 4, 11, 14, 15, crosswalk on the curve of the wider side",
        "2, 2, 3.5, 4, 14, 14, 15, crosswalk without depth",
        "2, 2, 3.5, 4, 14, 11, 15, crosswalk reversed",
        "2, 2, 3.5, 4, 11, 14, 14, stop line touching the crosswalk",
        "2, 2, 3.5, 4, 11, 14, 12, stop line inside the crosswalk"})
    void rejectsInvalidLayouts(int inbound, int outbound, double laneWidth, double radius,
            double near, double far, double stop, String reason) {
        assertThrows(IllegalArgumentException.class, () -> new IntersectionGeometry(
                inbound, outbound, laneWidth, radius, near, far, stop), reason);
    }

    @Test void rejectsUnknownLanesAndMissingApproaches() {
        assertThrows(IllegalArgumentException.class,
                () -> STANDARD.lane(Approach.NORTH, Flow.INBOUND, 2));
        assertThrows(IllegalArgumentException.class,
                () -> STANDARD.lane(Approach.NORTH, Flow.OUTBOUND, -1));
        assertThrows(NullPointerException.class, () -> STANDARD.lanes(null));
        assertThrows(NullPointerException.class, () -> STANDARD.crosswalk(null));
        assertThrows(NullPointerException.class, () -> STANDARD.stopLine(null));
        assertThrows(NullPointerException.class, () -> STANDARD.corner(null));
    }

    @Test void geometryCannotBeChanged() {
        List<Lane> lanes = STANDARD.lanes(Approach.NORTH);
        assertThrows(UnsupportedOperationException.class, lanes::clear);
        assertThrows(UnsupportedOperationException.class, () -> lanes.set(0, lanes.get(1)));
        assertEquals(4, STANDARD.lanes(Approach.NORTH).size());
        for (Class<?> type : List.of(Point.class, Lane.class, IntersectionGeometry.class,
                Rect.class, Segment.class, Corner.class))
            assertTrue(type.isRecord(), type + " should be a record");
    }
}
