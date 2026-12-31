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

/** Zooming, panning and their limits. JavaFX is never started. */
class ViewTest {
    private static final double EXACT = 1e-9;
    private static final double[][] SIZES = {{1036, 612}, {712, 376}, {500, 900}, {320.4, 180.6}};
    private static final Point ORIGIN = new Point(0, 0);

    private static void assertPoint(Point expected, Point actual, String what) {
        assertEquals(expected.x(), actual.x(), EXACT, what + " x");
        assertEquals(expected.y(), actual.y(), EXACT, what + " y");
    }

    @Test void theFirstViewIsExactlyTheFittedCamera() {
        for (double[] size : SIZES)
            assertEquals(Camera.fit(size[0], size[1]), View.FIT.camera(size[0], size[1]));
    }

    @Test void zoomingEnlargesTheFittedScale() {
        for (double[] size : SIZES) {
            Camera camera = new View(2.5, new Point(3, -4)).camera(size[0], size[1]);
            assertEquals(2.5 * Camera.fit(size[0], size[1]).pixelsPerMetre(), camera.pixelsPerMetre(), EXACT);
            assertEquals(new Point(3, -4), camera.centre());
        }
    }

    @ParameterizedTest(name = "{0} becomes {1}")
    @CsvSource({"-1, 1", "0, 1", "0.99, 1", "1, 1", "1.0000000000000002, 1", "1.5, 1.5", "4, 4",
        "4.01, 4", "Infinity, 4", "-Infinity, 1"})
    void theZoomStaysBetweenOneAndFour(double asked, double actual) {
        assertEquals(actual, new View(asked, ORIGIN).zoom());
    }

    @ParameterizedTest(name = "at {0}x the centre reaches {1} m")
    @CsvSource({"1, 0", "1.25, 6", "2, 15", "3, 20", "4, 22.5"})
    void eachAxisOfTheCentreHasItsOwnLimit(double zoom, double reach) {
        for (int side : new int[] {-1, 1}) {
            assertPoint(new Point(side * reach, 0), new View(zoom, new Point(side * 100, 0)).centre(), "east-west");
            assertPoint(new Point(0, side * reach), new View(zoom, new Point(0, side * 100)).centre(), "north-south");
            Point inside = new Point(side * reach * 0.9, -side * reach * 0.4);
            assertEquals(inside, new View(zoom, inside).centre(), "unchanged");
        }
    }

    /** At its limit the view ends where the fitted view ended, on the viewport's shorter side. */
    @Test void theLimitIsTheEdgeOfTheFittedSquare() {
        for (double zoom : new double[] {1, 1.7, 4}) {
            Camera camera = new View(zoom, new Point(-100, -100)).camera(900, 600);
            assertEquals(0, camera.screenY(-30), 1e-6);
        }
    }

    @ParameterizedTest(name = "({0}, {1}) m")
    @CsvSource({"0, 0", "10, -5", "-29, 12", "29.9, 29.9", "-1.75, -22"})
    void thePositionUnderThePointerStaysThereWhileZoomingInAndOut(double worldX, double worldY) {
        for (double[] size : SIZES) {
            Camera fitted = View.FIT.camera(size[0], size[1]);
            double x = fitted.screenX(worldX);
            double y = fitted.screenY(worldY);
            View view = View.FIT;
            for (double factor : new double[] {1.1, 1.5, 1.01, 2, 3, 0.8, 0.7, 0.9}) {
                view = view.zoomedAt(factor, x, y, size[0], size[1]);
                Camera camera = view.camera(size[0], size[1]);
                assertEquals(x, camera.screenX(worldX), 1e-6, view + " x");
                assertEquals(y, camera.screenY(worldY), 1e-6, view + " y");
            }
            assertTrue(view.zoom() > 1, "still zoomed in");
        }
    }

    @Test void theAnchorAlsoHoldsInAViewThatWasPanned() {
        View before = new View(2, new Point(8, -6));
        Point anchor = before.camera(1036, 612).toWorld(400, 350);
        View after = before.zoomedAt(1.6, 400, 350, 1036, 612);
        assertEquals(3.2, after.zoom(), EXACT);
        assertPoint(anchor, after.camera(1036, 612).toWorld(400, 350), "anchor");
    }

    @Test void manySmallStepsEqualOneLargeStep() {
        View once = View.FIT.zoomedAt(2, 700, 200, 1036, 612);
        View often = View.FIT;
        for (int i = 0; i < 64; i++) often = often.zoomedAt(Math.pow(2, 1 / 64.0), 700, 200, 1036, 612);
        assertEquals(once.zoom(), often.zoom(), EXACT);
        assertPoint(once.centre(), often.centre(), "centre");
    }

    @Test void zoomingOutEndsAtTheFittedViewFromAnywhere() {
        View corner = new View(4, new Point(22.5, -22.5));
        assertEquals(View.FIT, corner.zoomedAt(0.1, 17, 540, 1036, 612));
        View out = corner;
        for (int i = 0; i < 20; i++) out = out.zoomedAt(0.9, 17, 540, 1036, 612);
        assertEquals(View.FIT, out);
    }

    @Test void zoomingPastALimitChangesNothing() {
        View closest = new View(4, new Point(5, 5));
        assertSame(closest, closest.zoomedAt(1.5, 10, 10, 1036, 612));
        assertSame(View.FIT, View.FIT.zoomedAt(0.5, 10, 10, 1036, 612));
    }

    @Test void panningMovesTheDrawingByThatManyPixels() {
        for (double[] size : SIZES) {
            View before = new View(2, new Point(1, 2));
            View after = before.panned(35, -20, size[0], size[1]);
            Camera from = before.camera(size[0], size[1]);
            Camera to = after.camera(size[0], size[1]);
            assertEquals(from.screenX(4) + 35, to.screenX(4), EXACT);
            assertEquals(from.screenY(4) - 20, to.screenY(4), EXACT);
            assertEquals(before.zoom(), after.zoom());
        }
    }

    @Test void aFittedViewCannotBePanned() {
        assertEquals(View.FIT, View.FIT.panned(300, -200, 1036, 612));
    }

    @Test void panningStopsAtOneLimitAndStillMovesAlongTheOther() {
        View view = new View(2, ORIGIN).panned(-100_000, 20.4, 1036, 612);
        assertPoint(new Point(15, -1), view.centre(), "centre");
        assertEquals(view, view.panned(-50, 0, 1036, 612), "nothing left to pan");
    }

    @Test void theSameViewKeepsItsCentreAndExtentAtEverySize() {
        View view = new View(3, new Point(-7, 11));
        for (double[] size : SIZES) {
            Camera camera = view.camera(size[0], size[1]);
            assertPoint(view.centre(), camera.toWorld(size[0] / 2, size[1] / 2), "middle");
            assertEquals(20, Math.min(size[0], size[1]) / camera.pixelsPerMetre(), EXACT, "metres across");
        }
    }

    /** Whatever draws lanes or vehicles through the camera lands on the same pixels. */
    @Test void lanesKeepTheirPlaceBesideTheCentreLine() {
        for (View view : new View[] {View.FIT, new View(1.3, new Point(4, -6)), new View(4, new Point(-20, 9))}) {
            Camera camera = view.camera(1036, 612);
            for (Approach approach : Approach.values())
                for (Lane lane : StandardUrban.GEOMETRY.lanes(approach)) {
                    Point centre = lane.centreAt(20);
                    Point line = approach.pointAt(20, 0);
                    double pixels = Math.hypot(camera.screenX(centre.x()) - camera.screenX(line.x()),
                            camera.screenY(centre.y()) - camera.screenY(line.y()));
                    assertEquals((lane.index() + 0.5) * 3.5 * 10.2 * view.zoom(), pixels, 1e-6, view + " " + lane);
                }
        }
    }

    @Test void rejectsAViewThatMeansNothing() {
        assertThrows(NullPointerException.class, () -> new View(1, null));
        assertThrows(IllegalArgumentException.class, () -> new View(Double.NaN, ORIGIN));
        assertThrows(IllegalArgumentException.class, () -> View.FIT.zoomedAt(Double.NaN, 0, 0, 600, 600));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN})
    void aCameraNeedsAViewportWithASize(double bad) {
        assertThrows(IllegalArgumentException.class, () -> View.FIT.camera(bad, 600));
        assertThrows(IllegalArgumentException.class, () -> View.FIT.camera(600, bad));
    }
}
