package atlas.road;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.ConnectionPath.Pose;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.IntersectionGeometry.Segment;
import atlas.road.Lane.Flow;
import atlas.road.RoadGeometry.Arm;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Measurements and connection paths of configurable roads, in metres with +x east and +y south. */
class RoadGeometryTest {
    private static final double TOLERANCE = 1e-9;

    private static RoadGeometry geometry(RoadPreset preset) {
        return new RoadGeometry(preset.layout());
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private static void assertPoint(Point expected, Point actual, String what) {
        assertEquals(0, distance(expected, actual), TOLERANCE, what + ": " + expected + " and " + actual);
    }

    /** How far a point is from the nearest curb. 0 or less if it is not on the road. */
    private static double curbDistance(RoadGeometry geometry, Point point) {
        double closest = Double.POSITIVE_INFINITY;
        for (Approach approach : Approach.values()) {
            Corner corner = geometry.corner(approach);
            // How far the point is short of the straight sides of the block, moved in by the radius.
            double x = Math.max(0, Math.signum(corner.centre().x()) * (corner.centre().x() - point.x()));
            double y = Math.max(0, Math.signum(corner.centre().y()) * (corner.centre().y() - point.y()));
            closest = Math.min(closest, Math.hypot(x, y) - corner.radius());
        }
        return closest;
    }

    private static void assertGoodPath(RoadGeometry geometry, ConnectionPath path) {
        Connection connection = path.connection();
        Movement movement = connection.movement();
        double laneWidth = geometry.layout().laneWidth();
        String what = connection.toString();
        Arm entry = geometry.arm(movement.approach());
        Arm exit = geometry.arm(movement.exit());
        Lane in = geometry.lane(movement.approach(), Flow.INBOUND, connection.lane());
        Lane out = geometry.lane(movement.exit(), Flow.OUTBOUND, connection.target());

        assertEquals(-entry.stopLineDistance(), path.stopLinePosition(), TOLERANCE, what);
        assertTrue(path.bendStart() >= path.stopLinePosition() - TOLERANCE, what + " bends too early");
        assertTrue(path.exitDistance(path.bendEnd()) <= exit.stopLineDistance() + TOLERANCE, what + " bends too late");
        assertEquals(exit.crosswalkNear(), path.exitDistance(path.clearPosition()), TOLERANCE, what);
        assertEquals(12, path.exitDistance(path.positionAtExit(12)), TOLERANCE, what);
        for (double further : new double[] {0, 20, 150}) {
            double before = entry.stopLineDistance() + further;
            assertPoint(in.centreAt(before), path.pointAt(-before), what + " in");
            assertPoint(in.heading(), path.headingAt(-before), what + " in");
            double after = exit.stopLineDistance() + further;
            assertPoint(out.centreAt(after), path.pointAt(path.positionAtExit(after)), what + " out");
            assertPoint(out.heading(), path.headingAt(path.positionAtExit(after)), what + " out");
        }

        double step = 0.25;
        double end = path.positionAtExit(exit.stopLineDistance()) + 5;
        for (double at = path.stopLinePosition() - 5; at < end; at += step) {
            Point from = path.pointAt(at);
            Point to = path.pointAt(at + step);
            assertEquals(step, distance(from, to), 1e-4, what + " jumps at " + at);
            Point heading = path.headingAt(at);
            assertEquals(1, Math.hypot(heading.x(), heading.y()), TOLERANCE, what);
            assertTrue(distance(heading, path.headingAt(at + step)) <= step / path.minRadius() + TOLERANCE,
                    what + " has a corner at " + at);
            Point along = new Point((to.x() - from.x()) / step, (to.y() - from.y()) / step);
            assertTrue(distance(along, path.headingAt(at + step / 2)) < 0.02, what + " heads elsewhere at " + at);
            assertTrue(curbDistance(geometry, from) >= laneWidth / 2 - 1e-6, what + " nears the curb at " + at);
        }
    }

    @Test void standardUrbanIsTheRoadOfTheAdvancedDemo() {
        IntersectionGeometry fixed = StandardUrban.GEOMETRY;
        RoadGeometry road = geometry(RoadPreset.STANDARD_URBAN);
        for (Approach approach : Approach.values()) {
            assertEquals(new Arm(7, 7, 11, 14, 15), road.arm(approach));
            assertEquals(14, road.arm(approach).roadWidth());
            assertEquals(fixed.lanes(approach), road.lanes(approach));
            assertEquals(fixed.crosswalk(approach), road.crosswalk(approach));
            assertEquals(fixed.stopLine(approach), road.stopLine(approach));
            assertEquals(fixed.corner(approach), road.corner(approach));
        }
        assertEquals(16, road.paths().size());
        for (ConnectionPath path : road.paths()) {
            Connection connection = path.connection();
            assertEquals(connection.lane(), connection.target());
            var old = new MovementPath(fixed, connection.movement(), connection.lane());
            for (double at = -30; at <= 50; at += 0.5) {
                assertPoint(old.pointAt(at), path.pointAt(at), connection + " at " + at);
                assertPoint(old.headingAt(at), path.headingAt(at), connection + " at " + at);
                assertEquals(old.exitDistance(at), path.exitDistance(at), TOLERANCE);
            }
        }
    }

    @Test void asymmetricArmsHaveTheirOwnMeasurements() {
        RoadGeometry road = geometry(RoadPreset.ASYMMETRIC);
        // The wide arms end at the narrow road, and the narrow arms at the wide one.
        assertEquals(new Arm(10.5, 10.5, 9.5, 12.5, 13.5), road.arm(Approach.NORTH));
        assertEquals(new Arm(3.5, 3.5, 16.5, 19.5, 20.5), road.arm(Approach.EAST));
        assertEquals(new Rect(-10.5, -12.5, 10.5, -9.5), road.crosswalk(Approach.NORTH));
        assertEquals(new Rect(16.5, -3.5, 19.5, 3.5), road.crosswalk(Approach.EAST));
        assertEquals(new Segment(new Point(20.5, 0), new Point(20.5, -3.5)), road.stopLine(Approach.EAST));
        assertEquals(new Corner(new Point(-16.5, -9.5), 6, new Point(-10.5, -9.5), new Point(-16.5, -3.5)),
                road.corner(Approach.NORTH));
    }

    @Test void wideningOneArmLeavesTheOppositeArmsLanesInPlace() {
        RoadGeometry before = geometry(RoadPreset.STANDARD_URBAN);
        RoadGeometry after = new RoadGeometry(before.layout().withLaneCounts(Approach.NORTH, 4, 3));
        assertEquals(new Arm(14, 10.5, 11, 14, 15), after.arm(Approach.NORTH));
        assertEquals(before.arm(Approach.SOUTH), after.arm(Approach.SOUTH));
        for (Approach other : List.of(Approach.EAST, Approach.SOUTH, Approach.WEST))
            assertEquals(before.lanes(other), after.lanes(other));
        // East is beside the three outbound lanes and west beside the four inbound lanes.
        assertEquals(14.5, after.arm(Approach.EAST).crosswalkNear());
        assertEquals(18, after.arm(Approach.WEST).crosswalkNear());
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void presetPathsJoinTheirLanesSmoothlyAndStayOnTheRoad(RoadPreset preset) {
        RoadGeometry road = geometry(preset);
        assertEquals(preset.layout().connections(), road.paths().stream().map(ConnectionPath::connection).toList());
        for (ConnectionPath path : road.paths()) assertGoodPath(road, path);
    }

    /** Any inbound lane to any outbound lane, on roads whose arms all differ. */
    @Test void everyPossibleConnectionHasAGoodPath() {
        Random random = new Random(56);
        for (int i = 0; i < 40; i++) {
            RoadLayout layout = RoadPreset.RESIDENTIAL.layout()
                    .withLaneWidth(random.nextDouble(RoadLayout.MIN_LANE_WIDTH, RoadLayout.MAX_LANE_WIDTH))
                    .withCornerRadius(random.nextDouble(RoadLayout.MIN_CORNER_RADIUS, RoadLayout.MAX_CORNER_RADIUS));
            for (Approach approach : Approach.values())
                layout = layout.withLaneCounts(approach, random.nextInt(1, 5), random.nextInt(1, 5));
            RoadGeometry road = new RoadGeometry(layout);
            for (Approach approach : Approach.values())
                for (Turn turn : Turn.values())
                    for (int lane = 0; lane < layout.arm(approach).inboundLanes(); lane++)
                        for (int target = 0; target < layout.arm(turn.exit(approach)).outboundLanes(); target++)
                            assertGoodPath(road, road.path(
                                    new Connection(new Movement(approach, turn), lane, target)));
        }
    }

    @Test void editingATargetMovesOnlyTheExit() {
        RoadLayout layout = RoadPreset.DEDICATED_TURNS.layout();
        var straight = new Movement(Approach.NORTH, Turn.STRAIGHT);
        RoadGeometry road = new RoadGeometry(layout.withLaneUse(Approach.NORTH, 1,
                LaneUse.CLOSED.with(Turn.STRAIGHT, 2)));
        ConnectionPath path = road.paths().stream()
                .filter(each -> each.connection().movement().equals(straight)).findFirst().orElseThrow();
        assertEquals(new Connection(straight, 1, 2), path.connection());
        assertPoint(new Point(-5.25, -40), path.pointAt(-40), "in");
        assertPoint(new Point(-8.75, 40), path.pointAt(path.positionAtExit(40)), "out");
        assertTrue(path.minRadius() > 10 && Double.isFinite(path.minRadius()));
        assertTrue(path.positionAtExit(40) > 40, "the way across is a little longer");
    }

    @Test void aRoadWithProblemsCanStillBeDrawn() {
        RoadLayout layout = RoadPreset.STANDARD_URBAN.layout().withLaneCounts(Approach.WEST, 2, 1);
        assertEquals(2, layout.problems().size());
        RoadGeometry road = new RoadGeometry(layout);
        assertEquals(14, road.paths().size(), "all but the two without an outbound lane");
        Connection lost = layout.problems().getFirst().connections().getFirst();
        assertThrows(IllegalArgumentException.class, () -> road.path(lost));
        assertThrows(IllegalArgumentException.class,
                () -> road.path(new Connection(new Movement(Approach.NORTH, Turn.LEFT), 2, 0)));
        assertThrows(IllegalArgumentException.class, () -> road.lane(Approach.WEST, Flow.OUTBOUND, 1));
        assertThrows(IllegalArgumentException.class, () -> road.lane(Approach.WEST, Flow.INBOUND, -1));
    }

    @ParameterizedTest
    @EnumSource(RoadPreset.class)
    void opposingLeftTurnsPassAndCrossingTrafficDoesNot(RoadPreset preset) {
        RoadGeometry road = geometry(preset);
        List<ConnectionPath> lefts = new ArrayList<>();
        List<ConnectionPath> straights = new ArrayList<>();
        for (ConnectionPath path : road.paths())
            switch (path.connection().movement().turn()) {
                case LEFT -> lefts.add(path);
                case STRAIGHT -> straights.add(path);
                case RIGHT -> { }
            }
        for (ConnectionPath a : lefts)
            for (ConnectionPath b : lefts)
                if (Turn.STRAIGHT.exit(a.connection().movement().approach()) == b.connection().movement().approach())
                    assertTrue(a.closestDistance(b) > 3.4, a.connection() + " meets " + b.connection());
        for (ConnectionPath a : straights)
            for (ConnectionPath b : straights)
                if (!a.connection().movement().compatibleWith(b.connection().movement()))
                    assertTrue(a.closestDistance(b) < 0.25, a.connection() + " misses " + b.connection());
    }

    @Test void neighbouringLanesCanTurnSideBySide() {
        RoadGeometry road = geometry(RoadPreset.MAJOR_INTERSECTION);
        for (Turn turn : List.of(Turn.LEFT, Turn.RIGHT)) {
            var movement = new Movement(Approach.SOUTH, turn);
            ConnectionPath first = road.path(new Connection(movement, 2, 2));
            ConnectionPath second = road.path(new Connection(movement, 3, 3));
            assertEquals(3.5, first.closestDistance(second), 0.01, turn.toString());
        }
    }

    /** Both axles follow the path, so the body cuts the corner a little. */
    @Test void aLongVehicleKeepsOffTheCurbsOfTheMajorIntersection() {
        double halfLength = 6;
        double halfWidth = 1.25;
        RoadGeometry road = geometry(RoadPreset.MAJOR_INTERSECTION);
        for (ConnectionPath path : road.paths())
            for (double at = path.stopLinePosition() - 10; at < path.clearPosition() + 10; at += 0.1) {
                Pose pose = path.poseAt(at, 6);
                Point heading = pose.heading();
                assertEquals(1, Math.hypot(heading.x(), heading.y()), TOLERANCE);
                for (double along = -halfLength; along <= halfLength; along += 0.5)
                    for (double side : new double[] {-halfWidth, halfWidth}) {
                        Point edge = new Point(pose.centre().x() + heading.x() * along - heading.y() * side,
                                pose.centre().y() + heading.y() * along + heading.x() * side);
                        assertTrue(curbDistance(road, edge) > 0, path.connection() + " is over the curb at " + at);
                    }
            }
    }

    @Test void aPoseWithoutAWheelbaseIsOnThePath() {
        ConnectionPath path = geometry(RoadPreset.RESIDENTIAL)
                .path(new Connection(new Movement(Approach.WEST, Turn.RIGHT), 0, 0));
        double middle = (path.bendStart() + path.bendEnd()) / 2;
        assertEquals(new Pose(path.pointAt(middle), path.headingAt(middle)), path.poseAt(middle, 0));
        assertTrue(distance(path.pointAt(middle), path.poseAt(middle, 4).centre()) > 0.1);
        assertThrows(IllegalArgumentException.class, () -> path.poseAt(middle, -1));
        assertThrows(IllegalArgumentException.class, () -> path.poseAt(middle, Double.NaN));
    }
}
