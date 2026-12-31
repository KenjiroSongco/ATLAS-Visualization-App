package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Point;
import atlas.road.StandardUrban;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.RoadPainter;
import atlas.ui.viewport.SceneryPainter;
import atlas.ui.viewport.ViewportPainter;
import atlas.ui.viewport.ViewportPane;
import java.util.List;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Looks at the pixels of the signals, roofs and trees, and at the road they must leave alone. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class SceneryRenderingUiTest {
    private static final IntersectionGeometry ROAD = StandardUrban.GEOMETRY;
    /** Regular, wide, portrait, square and the smallest viewport. */
    private static final double[][] SIZES = {{1036, 612}, {1200, 400}, {500, 900}, {700, 700}, {320, 180}};

    /** The middle of each signal, as a distance along its arm and an offset to the inbound side. */
    private static final double SIGNAL_DISTANCE = 16.65;
    private static final double SIGNAL_OFFSET = 8.7;
    private static final double LENS_SPACING = 1.05;

    private static final List<Point> ROOFS = List.of(new Point(-24.75, -19.5),
            new Point(20, -24.9), new Point(25, 24.75), new Point(-24.75, 17.75));
    private static final List<Point> TREES = List.of(new Point(-17.2, -24.8),
            new Point(25.4, -16.2), new Point(14.8, 22), new Point(-15, 23.8));
    private static final Point GRASS = new Point(18, 18);

    /** A drawn viewport, looked up in metres. */
    private record Drawing(Image image, Camera camera, String name) {
        static Drawing of(ViewportPane pane, String name) {
            var parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            return new Drawing(pane.snapshot(parameters, null),
                    Camera.fit(pane.getWidth(), pane.getHeight()), name);
        }

        Color at(Point world) {
            return image.getPixelReader().getColor(
                    (int) camera.screenX(world.x()), (int) camera.screenY(world.y()));
        }

        int width() {
            return (int) image.getWidth();
        }

        int height() {
            return (int) image.getHeight();
        }

        int[] pixels() {
            int[] pixels = new int[width() * height()];
            image.getPixelReader().getPixels(
                    0, 0, width(), height(), PixelFormat.getIntArgbInstance(), pixels, 0, width());
            return pixels;
        }
    }

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    private static ViewportPainter roadAndScenery() {
        return SceneryPainter.over(new RoadPainter(ROAD), ROAD);
    }

    /** Unmanaged, so that it keeps the size a test gives it. */
    private static ViewportPane pane(ViewportPainter painter, double width, double height) {
        var pane = new ViewportPane();
        pane.setManaged(false);
        pane.setPainter(painter);
        new Scene(new Pane(pane));
        size(pane, width, height);
        return pane;
    }

    private static void size(ViewportPane pane, double width, double height) {
        pane.resize(width, height);
        pane.layout();
    }

    private static Drawing drawing(ViewportPainter painter, double width, double height) {
        return Drawing.of(pane(painter, width, height), (int) width + "x" + (int) height);
    }

    /** All four housings are dark, and their twelve lenses are the same grey. */
    private static void assertSignalsAreUnlit(Drawing drawing) {
        double darkest = 1;
        double lightest = 0;
        for (Approach approach : Approach.values()) {
            String what = drawing.name() + " " + approach;
            Color sidewalk = drawing.at(approach.pointAt(22.6, SIGNAL_OFFSET));
            for (int i = -1; i <= 1; i++) {
                Color lens = drawing.at(approach.pointAt(SIGNAL_DISTANCE + i * LENS_SPACING, SIGNAL_OFFSET));
                assertTrue(lens.getSaturation() < 0.1, what + " lens " + i + " has a hue: " + lens);
                assertTrue(sidewalk.getBrightness() - lens.getBrightness() > 0.15, what + " lens " + i);
                darkest = Math.min(darkest, lens.getBrightness());
                lightest = Math.max(lightest, lens.getBrightness());
            }
            for (int side : new int[] {-1, 1}) {
                Color housing = drawing.at(approach.pointAt(
                        SIGNAL_DISTANCE + side * LENS_SPACING / 2, SIGNAL_OFFSET));
                assertTrue(housing.getSaturation() < 0.15, what + " housing has a hue: " + housing);
                assertTrue(sidewalk.getBrightness() - housing.getBrightness() > 0.3,
                        what + " housing " + housing + " on " + sidewalk);
            }
        }
        // Lenses fall differently on the pixels of a small drawing, which blends their edges.
        double tolerance = drawing.camera().pixelsPerMetre() >= 4 ? 0.03 : 0.12;
        assertTrue(lightest - darkest < tolerance,
                drawing.name() + " lenses differ: " + darkest + " to " + lightest);
    }

    private static void assertLensesStandOut(Drawing drawing) {
        for (Approach approach : Approach.values())
            for (int side : new int[] {-1, 1}) {
                double lens = drawing.at(approach.pointAt(
                        SIGNAL_DISTANCE + side * LENS_SPACING, SIGNAL_OFFSET)).getBrightness();
                double between = drawing.at(approach.pointAt(
                        SIGNAL_DISTANCE + side * LENS_SPACING / 2, SIGNAL_OFFSET)).getBrightness();
                assertTrue(lens - between > 0.1, drawing.name() + " " + approach + ": " + lens + ", " + between);
            }
    }

    private static void assertRoofsAndTreesShow(Drawing drawing) {
        double grass = drawing.at(GRASS).getBrightness();
        for (Point roof : ROOFS)
            assertTrue(drawing.at(roof).getBrightness() > grass + 0.1, drawing.name() + " roof at " + roof);
        for (Point tree : TREES) {
            Color color = drawing.at(tree);
            assertTrue(color.getBrightness() < grass - 0.05, drawing.name() + " tree at " + tree + ": " + color);
            assertTrue(color.getGreen() > color.getRed() && color.getGreen() > color.getBlue(),
                    drawing.name() + " tree at " + tree + " is not green: " + color);
        }
    }

    @Test void theDashboardShowsUnlitSignalsInEveryPanelState() throws Exception {
        run(() -> {
            for (double[] size : new double[][] {{1440, 900}, {1536, 793}}) {
                Scene scene = scene(size[0], size[1]);
                for (int state = 0; state < 4; state++) {
                    controller(scene).panels().controlsOpenProperty().set((state & 1) == 1);
                    controller(scene).panels().analyticsOpenProperty().set(state >= 2);
                    finishTransitions(scene);
                    layout(scene);
                    var drawing = Drawing.of(controller(scene).viewport(), (int) size[0] + " state " + state);
                    assertSignalsAreUnlit(drawing);
                    assertRoofsAndTreesShow(drawing);
                }
            }
        });
    }

    @Test void everyShapeOfViewportShowsTheSignalsAndTheScenery() throws Exception {
        run(() -> {
            for (double[] size : SIZES) {
                Drawing drawing = drawing(roadAndScenery(), size[0], size[1]);
                assertSignalsAreUnlit(drawing);
                assertLensesStandOut(drawing);
                assertRoofsAndTreesShow(drawing);
            }
        });
    }

    /** Whether a point is on one of the signals or its shadow, give or take part of a pixel. */
    private static boolean nearSignal(Point world) {
        for (Approach approach : Approach.values()) {
            Point along = approach.outward();
            Point across = approach.pointAt(0, 1);
            double distance = along.x() * world.x() + along.y() * world.y();
            double offset = across.x() * world.x() + across.y() * world.y();
            if (distance > 14.5 && distance < 18.9 && offset > 7.4 && offset < 10) return true;
        }
        return false;
    }

    /** Every pixel of the road, the crossings and the sidewalks, apart from where the signals stand. */
    @Test void theRoadAndTheCrossingsLookAsTheyDidWithoutScenery() throws Exception {
        run(() -> {
            for (double[] size : SIZES) {
                Drawing before = drawing(new RoadPainter(ROAD), size[0], size[1]);
                Drawing after = drawing(roadAndScenery(), size[0], size[1]);
                int[] expected = before.pixels();
                int[] actual = after.pixels();
                int changed = 0;
                for (int i = 0; i < expected.length; i++) {
                    if (expected[i] == actual[i]) continue;
                    changed++;
                    Point world = after.camera().toWorld(
                            i % after.width() + 0.5, i / after.width() + 0.5);
                    boolean besideTheRoad = Math.min(Math.abs(world.x()), Math.abs(world.y())) > 11.6;
                    assertTrue(besideTheRoad || nearSignal(world), after.name() + " changed at " + world);
                }
                assertTrue(changed > 0, "the scenery was drawn");
                for (int x : new int[] {-18, 18})
                    for (int y : new int[] {-18, 18})
                        assertEquals(before.at(new Point(x, y)), after.at(new Point(x, y)),
                                after.name() + " grass at " + x + ", " + y);
            }
        });
    }

    @Test void aResizedViewportLooksLikeOneDrawnAtThatSize() throws Exception {
        run(() -> {
            ViewportPane resized = pane(roadAndScenery(), 1036, 612);
            for (double[] size : new double[][] {
                    {874, 494}, {712, 376}, {320, 180}, {500, 900}, {1516, 712}, {1036, 612}}) {
                size(resized, size[0], size[1]);
                assertLooksTheSame(drawing(roadAndScenery(), size[0], size[1]), Drawing.of(resized, "resized"));
            }
        });
    }

    /**
     * Every pixel, with the same alpha. JavaFX may round a blended edge differently from one drawing
     * to the next, so each of red, green and blue may be one level (of 255) apart, but no more.
     */
    private static void assertLooksTheSame(Drawing expected, Drawing actual) {
        assertEquals(expected.width(), actual.width(), expected.name() + " width");
        assertEquals(expected.height(), actual.height(), expected.name() + " height");
        int[] expectedPixels = expected.pixels();
        int[] actualPixels = actual.pixels();
        assertEquals(expectedPixels.length, actualPixels.length, expected.name() + " pixel count");
        int first = -1;
        int wrong = 0;
        int largest = 0;
        for (int i = 0; i < expectedPixels.length; i++) {
            int e = expectedPixels[i];
            int a = actualPixels[i];
            if (e == a) continue;
            int alpha = Math.abs((e >>> 24) - (a >>> 24));
            int rgb = Math.max(Math.abs((e >> 16 & 0xff) - (a >> 16 & 0xff)),
                    Math.max(Math.abs((e >> 8 & 0xff) - (a >> 8 & 0xff)), Math.abs((e & 0xff) - (a & 0xff))));
            if (alpha == 0 && rgb <= 1) continue;
            if (first < 0) first = i;
            wrong++;
            largest = Math.max(largest, Math.max(alpha, rgb));
        }
        if (wrong > 0)
            fail(String.format("%s: %d of %d pixels differ, by up to %d levels; first at (%d, %d),"
                            + " expected ARGB %08x but was %08x",
                    expected.name(), wrong, expectedPixels.length, largest,
                    first % expected.width(), first / expected.width(),
                    expectedPixels[first], actualPixels[first]));
    }

    @Test void theBackgroundsGraphicsStateDoesNotReachTheScenery() throws Exception {
        run(() -> {
            ViewportPainter careless = (graphics, camera) -> {
                graphics.translate(40, 40);
                graphics.scale(3, 3);
                graphics.setGlobalAlpha(0.5);
            };
            assertArrayEquals(drawing(SceneryPainter.over((graphics, camera) -> {}, ROAD), 600, 400).pixels(),
                    drawing(SceneryPainter.over(careless, ROAD), 600, 400).pixels());
        });
    }
}
