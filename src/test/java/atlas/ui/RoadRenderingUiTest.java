package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.Point;
import atlas.road.StandardUrban;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.RoadPainter;
import atlas.ui.viewport.ViewportPane;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Looks at the pixels of the drawn road at positions known in metres. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class RoadRenderingUiTest {
    private static final IntersectionGeometry ROAD = StandardUrban.GEOMETRY;

    private enum Surface { ASPHALT, MARKING, CONCRETE, GROUND, OTHER }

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

        void assertSurface(Surface expected, Point world, String what) {
            Color color = at(world);
            assertEquals(expected, surface(color), name + ": " + what + " at " + world + " is " + color);
        }

        /** The metres in view from the centre to the edge an arm runs to. */
        double reach(Approach approach) {
            boolean sideways = approach.outward().x() != 0;
            return (sideways ? camera.width() : camera.height()) / 2 / camera.pixelsPerMetre();
        }
    }

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    private static Surface surface(Color color) {
        if (color.getOpacity() < 1) return Surface.OTHER;
        if (color.getGreen() > color.getRed() + 0.02 && color.getGreen() > color.getBlue() + 0.04)
            return Surface.GROUND;
        double brightness = color.getBrightness();
        if (brightness >= 0.85) return Surface.MARKING;
        if (brightness >= 0.65) return Surface.CONCRETE;
        return brightness <= 0.45 ? Surface.ASPHALT : Surface.OTHER;
    }

    /** Unmanaged, so that it keeps the size a test gives it. */
    private static ViewportPane road(double width, double height) {
        var pane = new ViewportPane();
        pane.setManaged(false);
        pane.setPainter(new RoadPainter(ROAD));
        new Scene(new Pane(pane));
        size(pane, width, height);
        return pane;
    }

    private static void size(ViewportPane pane, double width, double height) {
        pane.resize(width, height);
        pane.layout();
    }

    private static Drawing drawing(double width, double height) {
        return Drawing.of(road(width, height), (int) width + "x" + (int) height);
    }

    /** One look at every part of the intersection, for scales from about 4 px/m. */
    private static void assertIntersection(Drawing drawing) {
        drawing.assertSurface(Surface.ASPHALT, new Point(0, 0), "centre");
        for (Approach approach : Approach.values()) {
            drawing.assertSurface(Surface.MARKING, approach.pointAt(12.5, 0.7), approach + " zebra bar");
            drawing.assertSurface(Surface.ASPHALT, approach.pointAt(12.5, 0), approach + " zebra gap");
            drawing.assertSurface(Surface.MARKING, approach.pointAt(15.25, 3), approach + " stop bar");
            drawing.assertSurface(Surface.ASPHALT, approach.pointAt(15.25, -3), approach + " outbound side");
            for (int side : new int[] {-1, 1}) {
                drawing.assertSurface(Surface.CONCRETE, approach.pointAt(19, side * 8.5), approach + " sidewalk");
                drawing.assertSurface(Surface.GROUND, approach.pointAt(18, side * 18), approach + " ground");
            }
        }
    }

    @Test void theDashboardShowsTheRoadInEveryPanelState() throws Exception {
        run(() -> {
            for (double[] size : new double[][] {{1440, 900}, {1536, 793}}) {
                Scene scene = scene(size[0], size[1]);
                ViewportPane viewport = controller(scene).viewport();
                for (int state = 0; state < 4; state++) {
                    controller(scene).panels().controlsOpenProperty().set((state & 1) == 1);
                    controller(scene).panels().analyticsOpenProperty().set(state >= 2);
                    finishTransitions(scene);
                    layout(scene);
                    var drawing = Drawing.of(viewport, (int) size[0] + " state " + state);
                    // A small dashboard with both panels open is covered by the legibility test.
                    if (drawing.camera().pixelsPerMetre() >= 4) assertIntersection(drawing);
                    else assertLegible(drawing);
                    assertClipped(drawing);
                }
            }
        });
    }

    private static void assertClipped(Drawing drawing) {
        var pixels = drawing.image().getPixelReader();
        int right = (int) drawing.image().getWidth() - 1;
        int bottom = (int) drawing.image().getHeight() - 1;
        for (int x : new int[] {2, right - 2})
            for (int y : new int[] {2, bottom - 2})
                assertEquals(0, pixels.getColor(x, y).getOpacity(), drawing.name() + " corner " + x + ", " + y);
        for (int[] edge : new int[][] {{right / 2, 1}, {right / 2, bottom - 1}, {1, bottom / 2}, {right - 1, bottom / 2}})
            assertEquals(1, pixels.getColor(edge[0], edge[1]).getOpacity(),
                    drawing.name() + " edge " + edge[0] + ", " + edge[1]);
    }

    @Test void everyShapeOfViewportShowsTheWholeIntersection() throws Exception {
        run(() -> {
            for (double[] size : new double[][] {{1036, 612}, {1516, 712}, {1200, 400}, {500, 900}, {700, 700}})
                assertIntersection(drawing(size[0], size[1]));
        });
    }

    /** Overlapping road pieces would show as a square or as seams of a slightly different grey. */
    @Test void theAsphaltIsOneEvenSurface() throws Exception {
        run(() -> {
            Drawing drawing = drawing(1200, 900);
            Color asphalt = drawing.at(new Point(0, 0));
            for (double x = -10.5; x <= 10.5; x += 0.25)
                for (double y = -10.5; y <= 10.5; y += 0.25)
                    if (Math.abs(x) <= 6 || Math.abs(y) <= 6)
                        assertEquals(asphalt, drawing.at(new Point(x, y)), "inside at " + x + ", " + y);
            for (Approach approach : Approach.values())
                for (double distance = 16; distance < drawing.reach(approach); distance += 0.1)
                    for (double offset : new double[] {-5.25, -1.75, 1.75, 5.25}) {
                        Point point = approach.pointAt(distance, offset);
                        assertEquals(asphalt, drawing.at(point), approach + " lane at " + point);
                    }
        });
    }

    @Test void theCurbFollowsTheCornerCurves() throws Exception {
        run(() -> {
            Drawing drawing = drawing(1200, 900);
            for (Approach approach : Approach.values()) {
                Corner corner = ROAD.corner(approach);
                Point centre = corner.centre();
                for (int degrees = 10; degrees <= 80; degrees += 5) {
                    double cos = Math.cos(Math.toRadians(degrees)) / corner.radius();
                    double sin = Math.sin(Math.toRadians(degrees)) / corner.radius();
                    // From the centre of the curve towards the curb.
                    double x = cos * (corner.start().x() - centre.x()) + sin * (corner.end().x() - centre.x());
                    double y = cos * (corner.start().y() - centre.y()) + sin * (corner.end().y() - centre.y());
                    String what = approach + " corner at " + degrees + " degrees";
                    drawing.assertSurface(Surface.CONCRETE, new Point(centre.x() + 3 * x, centre.y() + 3 * y), what);
                    drawing.assertSurface(Surface.ASPHALT, new Point(centre.x() + 5.2 * x, centre.y() + 5.2 * y), what);
                    double inside = corner.radius() - 0.15;
                    double outside = corner.radius() + 0.15;
                    assertTrue(drawing.at(new Point(centre.x() + inside * x, centre.y() + inside * y))
                            .getBrightness() > 0.6, what + ": curb");
                    assertTrue(drawing.at(new Point(centre.x() + outside * x, centre.y() + outside * y))
                            .getBrightness() < 0.45, what + ": gutter");
                }
            }
        });
    }

    @Test void theMarkingsAreWhereTheGeometrySays() throws Exception {
        run(() -> {
            Drawing drawing = drawing(1200, 900);
            for (Approach approach : Approach.values()) {
                for (int i = 0; i < 10; i++)
                    for (double distance : new double[] {11.2, 12.5, 13.8})
                        drawing.assertSurface(Surface.MARKING,
                                approach.pointAt(distance, -6.3 + 1.4 * i), approach + " bar " + i);
                for (int i = 1; i < 10; i++)
                    drawing.assertSurface(Surface.ASPHALT,
                            approach.pointAt(12.5, -7 + 1.4 * i), approach + " gap " + i);

                for (double offset = 0.25; offset <= 6; offset += 0.25) {
                    drawing.assertSurface(Surface.MARKING, approach.pointAt(15.25, offset), approach + " stop bar");
                    drawing.assertSurface(Surface.ASPHALT, approach.pointAt(15.25, -offset), approach + " leaving");
                }
                // Lane lines and the centre line stop before the crosswalk, and the zebra ends there too.
                for (double offset = -6; offset <= 6; offset += 0.25)
                    for (double distance : new double[] {10.8, 14.5})
                        drawing.assertSurface(Surface.ASPHALT,
                                approach.pointAt(distance, offset), approach + " beside the crosswalk");

                double edge = drawing.reach(approach) - 0.1;
                for (double distance = 15.6; distance < edge; distance += 0.1)
                    drawing.assertSurface(Surface.MARKING, approach.pointAt(distance, 0), approach + " centre line");
                for (double lane : new double[] {-3.5, 3.5}) {
                    int marked = 0;
                    int clear = 0;
                    for (double distance = 16; distance < edge; distance += 0.1) {
                        Surface seen = surface(drawing.at(approach.pointAt(distance, lane)));
                        if (seen == Surface.MARKING) marked++;
                        if (seen == Surface.ASPHALT) clear++;
                    }
                    assertTrue(marked > 40 && clear > 40, approach + " separator " + lane
                            + " is dashed: " + marked + " marked, " + clear + " clear");
                }
            }
        });
    }

    private static void assertStandsOut(Drawing drawing, Point marking, Point beside, String what) {
        double contrast = drawing.at(marking).getBrightness() - drawing.at(beside).getBrightness();
        assertTrue(contrast > 0.25, drawing.name() + ": " + what + " contrast " + contrast);
    }

    private static void assertLegible(Drawing drawing) {
        for (Approach approach : Approach.values()) {
            for (int i = 0; i < 9; i++)
                assertStandsOut(drawing, approach.pointAt(12.5, -6.3 + 1.4 * i),
                        approach.pointAt(12.5, -5.6 + 1.4 * i), approach + " zebra bar " + i);
            assertStandsOut(drawing, approach.pointAt(15.25, 1.75), approach.pointAt(15.25, -1.75),
                    approach + " stop bar");
            assertStandsOut(drawing, approach.pointAt(22, 0), approach.pointAt(22, 1.75),
                    approach + " centre line");
            for (int side : new int[] {-1, 1}) {
                assertStandsOut(drawing, approach.pointAt(18.5, side * 3.5), approach.pointAt(18.5, side * 1.75),
                        approach + " lane line");
                drawing.assertSurface(Surface.GROUND, approach.pointAt(18, side * 18), "ground");
            }
        }
    }

    @Test void theSmallestViewportIsStillLegible() throws Exception {
        run(() -> assertLegible(drawing(320, 180)));
    }

    private static int[] pixels(ViewportPane pane) {
        Image image = Drawing.of(pane, "").image();
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return pixels;
    }

    @Test void aResizedRoadLooksLikeOneDrawnAtThatSize() throws Exception {
        run(() -> {
            ViewportPane resized = road(1036, 612);
            for (double[] size : new double[][] {{874, 494}, {712, 376}, {320, 180}, {1516, 712}, {1036, 612}}) {
                size(resized, size[0], size[1]);
                assertArrayEquals(pixels(road(size[0], size[1])), pixels(resized), size[0] + "x" + size[1]);
            }
        });
    }
}
