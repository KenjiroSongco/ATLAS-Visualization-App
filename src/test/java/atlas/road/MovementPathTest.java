package atlas.road;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Lane.Flow;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MovementPathTest {
    private static final IntersectionGeometry GEOMETRY = StandardUrban.GEOMETRY;
    private static final double TOLERANCE = 1e-9;

    private static List<MovementPath> paths() {
        List<MovementPath> paths = new ArrayList<>();
        for (Approach approach : Approach.values())
            for (Turn turn : Turn.values())
                for (int lane = 0; lane < 2; lane++)
                    if (turn.allowedFrom(lane, 2))
                        paths.add(new MovementPath(GEOMETRY, new Movement(approach, turn), lane));
        return paths;
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private static void assertPoint(Point expected, Point actual, String what) {
        assertEquals(0, distance(expected, actual), TOLERANCE, what + ": " + expected + " and " + actual);
    }

    @Test void turnsLeaveOnTheRightArms() {
        assertEquals(Approach.EAST, Turn.LEFT.exit(Approach.NORTH), "heading south, left is east");
        assertEquals(Approach.SOUTH, Turn.STRAIGHT.exit(Approach.NORTH));
        assertEquals(Approach.WEST, Turn.RIGHT.exit(Approach.NORTH));
        assertEquals(Approach.NORTH, Turn.LEFT.exit(Approach.WEST));
        assertEquals(Approach.SOUTH, Turn.RIGHT.exit(Approach.WEST));
    }

    @Test void bothLanesAreSharedWithTrafficGoingStraight() {
        assertTrue(Turn.LEFT.allowedFrom(0, 2) && Turn.STRAIGHT.allowedFrom(0, 2));
        assertTrue(Turn.RIGHT.allowedFrom(1, 2) && Turn.STRAIGHT.allowedFrom(1, 2));
        assertFalse(Turn.LEFT.allowedFrom(1, 2) || Turn.RIGHT.allowedFrom(0, 2));
        assertThrows(IllegalArgumentException.class,
                () -> new MovementPath(GEOMETRY, new Movement(Approach.NORTH, Turn.LEFT), 1));
    }

    @Test void pathsStartAndEndInTheMiddleOfTheirLanes() {
        for (MovementPath path : paths()) {
            Lane in = GEOMETRY.lane(path.movement().approach(), Flow.INBOUND, path.lane());
            Lane out = GEOMETRY.lane(path.movement().exit(), Flow.OUTBOUND, path.lane());
            for (double before : new double[] {15, 40, 150}) {
                assertPoint(in.centreAt(before), path.pointAt(-before), path.movement() + " in");
                assertPoint(in.heading(), path.headingAt(-before), path.movement() + " in");
            }
            double exit = path.exitDistance(0);
            for (double after : new double[] {15, 40, 150}) {
                assertPoint(out.centreAt(after), path.pointAt(after - exit), path.movement() + " out");
                assertPoint(out.heading(), path.headingAt(after - exit), path.movement() + " out");
            }
        }
    }

    @Test void positionsAreDistancesAlongAPathWithoutCorners() {
        double step = 0.01;
        for (MovementPath path : paths())
            for (double at = -20; at < 30; at += step) {
                String what = path.movement() + " at " + at;
                assertEquals(step, distance(path.pointAt(at), path.pointAt(at + step)), 1e-5, what);
                Point heading = path.headingAt(at);
                assertEquals(1, Math.hypot(heading.x(), heading.y()), TOLERANCE, what);
                assertTrue(distance(heading, path.headingAt(at + step)) < 0.002, what + " turns abruptly");
            }
    }

    @Test void rightTurnsKeepOffTheCurb() {
        for (Approach approach : Approach.values()) {
            var path = new MovementPath(GEOMETRY, new Movement(approach, Turn.RIGHT), 1);
            var corner = GEOMETRY.corner(approach);
            for (double at = path.curveStart(); at <= path.curveEnd(); at += 0.1)
                assertEquals(1.75, distance(corner.centre(), path.pointAt(at)) - corner.radius(), 1e-6);
        }
    }

    private static double closest(MovementPath a, MovementPath b) {
        double closest = Double.POSITIVE_INFINITY;
        for (double i = -15; i <= 25; i += 0.25)
            for (double j = -15; j <= 25; j += 0.25)
                closest = Math.min(closest, distance(a.pointAt(i), b.pointAt(j)));
        return closest;
    }

    /** From different arms, so that no path starts as another one does. */
    @Test void compatiblePathsStayALaneApartAndCrossingOnesAreConflicts() {
        int compatible = 0;
        for (MovementPath a : paths())
            for (MovementPath b : paths()) {
                assertEquals(a.movement().compatibleWith(b.movement()), b.movement().compatibleWith(a.movement()));
                if (a.movement().approach() == b.movement().approach()
                        || !a.movement().compatibleWith(b.movement())) continue;
                compatible++;
                double closest = closest(a, b);
                assertTrue(closest > 3.4, a.movement() + " and " + b.movement() + " come within " + closest);
            }
        assertTrue(compatible > 0);
        var straight = new Movement(Approach.NORTH, Turn.STRAIGHT);
        assertFalse(straight.compatibleWith(new Movement(Approach.SOUTH, Turn.LEFT)));
        assertFalse(straight.compatibleWith(new Movement(Approach.EAST, Turn.STRAIGHT)));
        assertTrue(new Movement(Approach.NORTH, Turn.LEFT).compatibleWith(new Movement(Approach.SOUTH, Turn.LEFT)));
    }
}
