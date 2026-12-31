package atlas.ui.viewport;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Lane;
import atlas.road.Point;
import atlas.road.StandardUrban;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Converting between metres and logical pixels. JavaFX is never started. */
class CameraTest {
    private static final double EXACT = 1e-9;

    private static void assertPoint(double x, double y, Point actual) {
        assertEquals(x, actual.x(), EXACT, "x");
        assertEquals(y, actual.y(), EXACT, "y");
    }

    @ParameterizedTest(name = "{0}x{1} is {2} px/m")
    @CsvSource({"1036, 612, 10.2", "712, 376, 6.266666666666667", "300, 600, 5", "480, 480, 8",
        "684.8, 263.2, 4.386666666666667"})
    void fitCentresSixtyMetresOnTheShorterSide(double width, double height, double scale) {
        Camera camera = Camera.fit(width, height);
        assertEquals(scale, camera.pixelsPerMetre(), EXACT);
        assertEquals(width / 2, camera.screenX(0), EXACT);
        assertEquals(height / 2, camera.screenY(0), EXACT);

        double left = camera.screenX(-30);
        double top = camera.screenY(-30);
        double right = camera.screenX(30);
        double bottom = camera.screenY(30);
        assertEquals(Math.min(width, height), right - left, EXACT, "60 m across");
        assertEquals(right - left, bottom - top, EXACT, "the same scale both ways");
        assertEquals(0, Math.min(left, top), EXACT, "touches the shorter side");
        assertTrue(left >= -EXACT && top >= -EXACT
                && right <= width + EXACT && bottom <= height + EXACT, "all of it is in view");
    }

    @Test void theArmsPointTheirCompassWayOnScreen() {
        Camera camera = Camera.fit(600, 600);
        for (Object[] row : new Object[][] {{Approach.NORTH, 300, 100}, {Approach.EAST, 500, 300},
                {Approach.SOUTH, 300, 500}, {Approach.WEST, 100, 300}}) {
            Point end = ((Approach) row[0]).pointAt(20, 0);
            assertEquals((int) row[1], camera.screenX(end.x()), EXACT, row[0] + " x");
            assertEquals((int) row[2], camera.screenY(end.y()), EXACT, row[0] + " y");
        }
    }

    @Test void positionsAreNotRoundedToPixels() {
        Camera camera = Camera.fit(1036, 612);
        assertEquals(518.102, camera.screenX(0.01), EXACT);
        assertEquals(305.898, camera.screenY(-0.01), EXACT);
    }

    @Test void theCentreIsShownInTheMiddleAtAnyScale() {
        Camera camera = new Camera(800, 500, new Point(12.5, -7.25), 18);
        assertEquals(400, camera.screenX(12.5), EXACT);
        assertEquals(250, camera.screenY(-7.25), EXACT);
        assertEquals(418, camera.screenX(13.5), EXACT);
        assertEquals(268, camera.screenY(-6.25), EXACT);
        assertPoint(12.5, -7.25, camera.toWorld(400, 250));
    }

    @ParameterizedTest(name = "{0}x{1} centred on ({2}, {3}) at {4} px/m")
    @CsvSource({"1036, 612, 0, 0, 10.2", "712.4, 376.8, 0, 0, 6.28", "309, 128, -41.3, 17.7, 0.75",
        "1516, 712, 29.9, -30, 240"})
    void goingToTheScreenAndBackChangesNothing(
            double width, double height, double x, double y, double scale) {
        Camera camera = new Camera(width, height, new Point(x, y), scale);
        for (Approach approach : Approach.values())
            for (Lane lane : StandardUrban.GEOMETRY.lanes(approach))
                for (double distance : new double[] {0, 15, 30, 1234.567}) {
                    Point world = lane.centreAt(distance);
                    assertPoint(world.x(), world.y(),
                            camera.toWorld(camera.screenX(world.x()), camera.screenY(world.y())));
                }
        for (double[] at : new double[][] {{0, 0}, {width, height}, {33.3, 71.9}, {-20, height + 5}}) {
            Point world = camera.toWorld(at[0], at[1]);
            assertEquals(at[0], camera.screenX(world.x()), EXACT);
            assertEquals(at[1], camera.screenY(world.y()), EXACT);
        }
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsAnInvalidSizeOrScale(double bad) {
        Point centre = new Point(0, 0);
        assertThrows(IllegalArgumentException.class, () -> Camera.fit(bad, 600));
        assertThrows(IllegalArgumentException.class, () -> Camera.fit(600, bad));
        assertThrows(IllegalArgumentException.class, () -> new Camera(bad, 600, centre, 10));
        assertThrows(IllegalArgumentException.class, () -> new Camera(600, bad, centre, 10));
        assertThrows(IllegalArgumentException.class, () -> new Camera(600, 600, centre, bad));
    }

    @Test void rejectsAMissingCentre() {
        assertThrows(NullPointerException.class, () -> new Camera(600, 600, null, 10));
    }

    /** The largest double is finite but its position on screen is not. */
    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
        Double.MAX_VALUE})
    void rejectsPositionsThatAreNotFiniteOnScreen(double bad) {
        Camera camera = Camera.fit(1036, 612);
        assertThrows(IllegalArgumentException.class, () -> camera.screenX(bad));
        assertThrows(IllegalArgumentException.class, () -> camera.screenY(bad));
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsScreenPositionsThatAreNotFinite(double bad) {
        Camera camera = Camera.fit(1036, 612);
        assertThrows(IllegalArgumentException.class, () -> camera.toWorld(bad, 0));
        assertThrows(IllegalArgumentException.class, () -> camera.toWorld(0, bad));
    }
}
