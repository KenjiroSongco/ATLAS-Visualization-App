package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.ui.viewport.Camera;
import atlas.ui.viewport.ViewportPainter;
import atlas.ui.viewport.ViewportPane;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** The viewport's canvas: where it is, how positions map onto it and when it is redrawn. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class ViewportUiTest {
    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    /** Remembers the camera of every redraw. */
    private static class Recorder implements ViewportPainter {
        final List<Camera> cameras = new ArrayList<>();

        @Override public void paint(GraphicsContext graphics, Camera camera) {
            cameras.add(camera);
        }
    }

    /** A 2 m square, given by its centre in metres. */
    private record Mark(double x, double y, Color color) {}

    private static final List<Mark> MARKS = List.of(new Mark(0, 0, Color.BLACK),
            new Mark(0, -25, Color.RED), new Mark(25, 0, Color.LIME),
            new Mark(0, 25, Color.BLUE), new Mark(-25, 0, Color.MAGENTA));

    private static final class MarkPainter extends Recorder {
        @Override public void paint(GraphicsContext graphics, Camera camera) {
            super.paint(graphics, camera);
            double side = 2 * camera.pixelsPerMetre();
            for (Mark mark : MARKS) {
                graphics.setFill(mark.color());
                graphics.fillRect(camera.screenX(mark.x() - 1), camera.screenY(mark.y() - 1), side, side);
            }
        }
    }

    private static ViewportPane viewport(Scene scene) {
        return controller(scene).viewport();
    }

    private static Canvas canvas(ViewportPane viewport) {
        return (Canvas) viewport.getChildrenUnmodifiable().get(0);
    }

    private static <T extends ViewportPainter> T paintWith(Scene scene, T painter) {
        viewport(scene).setPainter(painter);
        layout(scene);
        return painter;
    }

    private static void show(Scene scene, boolean controls, boolean analytics) {
        controller(scene).panels().controlsOpenProperty().set(controls);
        controller(scene).panels().analyticsOpenProperty().set(analytics);
        finishTransitions(scene);
        layout(scene);
    }

    private static void showState(Scene scene, int state) {
        show(scene, (state & 1) == 1, state >= 2);
    }

    /** Scene has no public setter for its size, but a window that is not shown can pass one on. */
    private static void resize(Scene scene, double width, double height) throws Exception {
        for (Object[] side : new Object[][] {{"setWidth", width}, {"setHeight", height}}) {
            var setter = Scene.class.getDeclaredMethod((String) side[0], double.class);
            setter.setAccessible(true);
            setter.invoke(scene, side[1]);
        }
        scene.getRoot().resize(width, height);
        layout(scene);
    }

    private static Color color(Image image, double x, double y) {
        return image.getPixelReader().getColor((int) x, (int) y);
    }

    /** Only the pane itself, on a transparent background, at a number of device pixels per pixel. */
    private static WritableImage picture(ViewportPane pane, double density) {
        var parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(density, density));
        return pane.snapshot(parameters, null);
    }

    private static WritableImage picture(Scene scene, double density) {
        return picture(viewport(scene), density);
    }

    /** The canvas covers the host, and the last redraw used a camera fitted to it. */
    private static void assertAligned(Scene scene, Recorder painter, String what) {
        Canvas canvas = canvas(viewport(scene));
        Bounds host = bounds(scene, "viewportHost");
        Bounds drawn = canvas.localToScene(canvas.getLayoutBounds());
        // A window that ends between two device pixels can round the canvas up by part of a pixel.
        assertEquals(host.getMinX(), drawn.getMinX(), 0.01, what + " x");
        assertEquals(host.getMinY(), drawn.getMinY(), 0.01, what + " y");
        assertEquals(host.getWidth(), drawn.getWidth(), 1, what + " width");
        assertEquals(host.getHeight(), drawn.getHeight(), 1, what + " height");
        assertFalse(painter.cameras.isEmpty(), what + " was drawn");
        assertEquals(Camera.fit(canvas.getWidth(), canvas.getHeight()), painter.cameras.getLast(), what);
    }

    private static void assertEachRedrawHadANewSize(Recorder painter) {
        for (int i = 1; i < painter.cameras.size(); i++)
            assertNotEquals(painter.cameras.get(i - 1), painter.cameras.get(i), "redraw " + i);
    }

    /**
     * Looks just inside and just outside every side of each mark. The expected positions come from
     * the host's bounds rather than the camera, so an offset or a wrong scale shows up.
     */
    private static void assertMarksAreInPlace(
            Image image, double centreX, double centreY, double scale, String what) {
        for (Mark mark : MARKS)
            for (double[] side : new double[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                for (double distance : new double[] {0.7, 1.3}) {
                    double x = centreX + (mark.x() + side[0] * distance) * scale;
                    double y = centreY + (mark.y() + side[1] * distance) * scale;
                    assertEquals(distance < 1, color(image, x, y).equals(mark.color()),
                            what + ": " + mark + " at " + x + ", " + y);
                }
    }

    private static void assertMarksAreInPlace(Scene scene, String what) {
        Bounds host = bounds(scene, "viewportHost");
        assertMarksAreInPlace(scene.snapshot(null), host.getCenterX(), host.getCenterY(),
                Math.min(host.getWidth(), host.getHeight()) / 60, what);
    }

    @Test void theDrawingIsAllThereIsInTheHostAndTakesNoInput() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var host = (StackPane) node(scene, "viewportHost");
            assertEquals(List.of(viewport(scene)), host.getChildren());
            assertEquals(host.getLayoutBounds(), viewport(scene).getLayoutBounds());

            assertTrue(viewport(scene).isMouseTransparent());
            assertFalse(viewport(scene).isFocusTraversable());
            assertFalse(canvas(viewport(scene)).isFocusTraversable());
        });
    }

    @Test void nothingIsDrawnWithoutAPainter() throws Exception {
        run(() -> {
            var pane = new ViewportPane();
            // As in the app, not the root itself: JavaFX's stylesheet gives a scene's root a background.
            layout(new Scene(new StackPane(pane), 400, 300));
            var image = picture(pane, 1);
            assertEquals(400, image.getWidth());
            assertEquals(300, image.getHeight());
            for (double x = 0.5; x < image.getWidth(); x += 47)
                for (double y = 0.5; y < image.getHeight(); y += 47)
                    assertEquals(0, color(image, x, y).getOpacity(), x + ", " + y);
        });
    }

    /** Otherwise the host would ask for the canvas's old size and could not shrink again. */
    @Test void theCanvasAsksForNoRoomOfItsOwn() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            for (double[] size : new double[][] {{1440, 900}, {1920, 1000}, {1440, 900}}) {
                resize(scene, size[0], size[1]);
                assertEquals(0, viewport(scene).minWidth(-1));
                assertEquals(0, viewport(scene).minHeight(-1));
                assertEquals(0, viewport(scene).prefWidth(-1));
                assertEquals(0, viewport(scene).prefHeight(-1));
            }
            assertEquals(1036, bounds(scene, "viewportHost").getWidth(), 2);
            assertEquals(612, bounds(scene, "viewportHost").getHeight(), 2);
        });
    }

    @Test void metresLandOnTheRightPixelsInEveryPanelState() throws Exception {
        run(() -> {
            for (double[] size : new double[][] {{1440, 900}, {1536, 793}}) {
                Scene scene = scene(size[0], size[1]);
                var painter = paintWith(scene, new MarkPainter());
                for (int state = 0; state < 4; state++) {
                    showState(scene, state);
                    String what = (int) size[0] + " state " + state;
                    assertAligned(scene, painter, what);
                    assertMarksAreInPlace(scene, what);
                }
            }
        });
    }

    @Test void theDrawingFollowsBothPanelsWhileTheyMove() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var painter = paintWith(scene, new MarkPainter());
            fire(scene, "controlsToggle");
            fire(scene, "analyticsToggle");
            for (double millis : new double[] {25, 75, 125, 175, 225, 250}) {
                hold(scene, controller(scene).controlsTransition(), millis);
                hold(scene, controller(scene).analyticsTransition(), millis);
                assertAligned(scene, painter, millis + " ms");
                assertMarksAreInPlace(scene, millis + " ms");
            }
            assertEachRedrawHadANewSize(painter);
        });
    }

    @Test void theDrawingFollowsTheWindowAcrossDensities() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var painter = paintWith(scene, new Recorder());
            for (int state = 0; state < 4; state++) {
                showState(scene, state);
                for (double[] size : new double[][] {
                        {1280, 700}, {1008, 488}, {853, 400}, {1920, 1000}, {1440, 900}}) {
                    resize(scene, size[0], size[1]);
                    assertAligned(scene, painter, (int) size[0] + " state " + state);
                }
            }
            assertEachRedrawHadANewSize(painter);
        });
    }

    @Test void theCornersAreRoundedLikeTheHostAtEverySize() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            paintWith(scene, (graphics, camera) -> {
                graphics.setFill(Color.RED);
                graphics.fillRect(-50, -50, camera.width() + 100, camera.height() + 100);
            });
            for (int state = 0; state < 4; state++) {
                showState(scene, state);
                var image = picture(scene, 1);
                double right = image.getWidth() - 1;
                double bottom = image.getHeight() - 1;
                assertEquals(bounds(scene, "viewportHost").getWidth(), image.getWidth(), 1);
                assertEquals(bounds(scene, "viewportHost").getHeight(), image.getHeight(), 1);
                for (boolean east : new boolean[] {false, true})
                    for (boolean south : new boolean[] {false, true}) {
                        String corner = "state " + state + " east " + east + " south " + south;
                        // On the diagonal, a 14px radius cuts the edge about 4px from both sides.
                        assertEquals(0, color(image, east ? right - 2 : 2, south ? bottom - 2 : 2)
                                .getOpacity(), corner + " is cut");
                        assertEquals(Color.RED, color(image, east ? right - 6 : 6, south ? bottom - 6 : 6),
                                corner + " is cut no further");
                    }
                assertEquals(Color.RED, color(image, right / 2, 1), "top edge");
                assertEquals(Color.RED, color(image, right / 2, bottom - 1), "bottom edge");
                assertEquals(Color.RED, color(image, 1, bottom / 2), "left edge");
                assertEquals(Color.RED, color(image, right - 1, bottom / 2), "right edge");

                Bounds host = bounds(scene, "viewportHost");
                assertEquals(Color.web("#F2F2F2"),
                        color(scene.snapshot(null), host.getMinX() + 1, host.getMinY() + 1),
                        "the dashboard shows past the corner");
            }
        });
    }

    @Test void theScreenDensityChangesNeitherTheCameraNorThePositions() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var painter = paintWith(scene, new MarkPainter());
            Camera camera = painter.cameras.getLast();
            int redraws = painter.cameras.size();
            for (double density : new double[] {1, 1.25, 2}) {
                var image = picture(scene, density);
                assertEquals(camera.width() * density, image.getWidth(), 1);
                assertMarksAreInPlace(image, camera.width() / 2 * density, camera.height() / 2 * density,
                        Math.min(camera.width(), camera.height()) / 60 * density, density + "x");
            }
            assertEquals(redraws, painter.cameras.size());
            assertEquals(1036, camera.width(), 2, "logical pixels");
        });
    }

    @Test void changesBeforeALayoutAreDrawnOnce() throws Exception {
        run(() -> {
            var pane = new ViewportPane();
            var painter = new Recorder();
            pane.setPainter(painter);
            pane.resize(300, 200);
            pane.resize(400, 200);
            pane.resize(400, 300);
            assertEquals(List.of(), painter.cameras, "waits for the layout");
            pane.layout();
            assertEquals(List.of(Camera.fit(400, 300)), painter.cameras);
        });
    }

    @Test void aLayoutThatKeepsTheSizeDrawsNothing() throws Exception {
        run(() -> {
            var pane = new ViewportPane();
            var painter = new Recorder();
            pane.setPainter(painter);
            pane.resize(400, 300);
            pane.layout();
            for (int i = 0; i < 5; i++) {
                pane.requestLayout();
                pane.layout();
            }
            pane.resize(250, 300);
            pane.resize(400, 300);
            pane.layout();
            assertEquals(1, painter.cameras.size());
        });
    }

    @Test void nothingIsDrawnUntilThereIsRoom() throws Exception {
        run(() -> {
            var pane = new ViewportPane();
            var painter = new Recorder();
            pane.setPainter(painter);
            pane.layout();
            for (double[] size : new double[][] {{0, 0}, {300, 0}, {0, 300}}) {
                pane.resize(size[0], size[1]);
                pane.layout();
            }
            assertEquals(List.of(), painter.cameras);
            for (int i = 1; i <= 2; i++) {
                pane.resize(400, 300);
                pane.layout();
                assertEquals(i, painter.cameras.size(), "drawn again after having no room");
                pane.resize(0, 0);
                pane.layout();
                assertEquals(0, canvas(pane).getWidth());
                assertEquals(i, painter.cameras.size());
            }
        });
    }

    @Test void aNewPainterIsUsedOnceWithoutAResize() throws Exception {
        run(() -> {
            var pane = new ViewportPane();
            var first = new Recorder();
            var skipped = new Recorder();
            var second = new Recorder();
            pane.setPainter(first);
            pane.resize(400, 300);
            pane.layout();
            pane.setPainter(skipped);
            pane.setPainter(second);
            pane.layout();
            pane.layout();
            assertEquals(1, first.cameras.size());
            assertEquals(0, skipped.cameras.size(), "replaced before the layout");
            assertEquals(List.of(Camera.fit(400, 300)), second.cameras);
            assertThrows(NullPointerException.class, () -> pane.setPainter(null));
        });
    }

    /** A translucent fill would get darker if the last drawing were still there. */
    @Test void everyRedrawStartsFromACleanCanvas() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            List<String> starts = new ArrayList<>();
            ViewportPainter careless = (graphics, camera) -> {
                starts.add(graphics.getTransform().isIdentity() + " " + graphics.getGlobalAlpha());
                graphics.setGlobalAlpha(0.5);
                graphics.setFill(Color.RED);
                graphics.fillRect(0, 0, camera.width(), camera.height());
                graphics.translate(40, 40);
                graphics.scale(3, 3);
            };
            paintWith(scene, careless);
            Color once = color(picture(scene, 1), 300, 200);
            assertEquals(0.5, once.getOpacity(), 0.01);
            for (int state : new int[] {1, 3, 2, 0}) {
                showState(scene, state);
                assertEquals(once, color(picture(scene, 1), 300, 200), "state " + state);
            }
            paintWith(scene, careless);
            assertEquals(once, color(picture(scene, 1), 300, 200), "same size");
            assertTrue(starts.size() >= 6, "redraws: " + starts.size());
            for (String start : starts) assertEquals("true 1.0", start);
        });
    }

    @Test void aPainterThatFailsLeavesTheGraphicsStateAsItWas() throws Exception {
        run(() -> {
            var pane = new ViewportPane();
            pane.setPainter((graphics, camera) -> {
                graphics.translate(40, 40);
                graphics.setGlobalAlpha(0.5);
                throw new IllegalStateException("broken painter");
            });
            pane.resize(400, 300);
            assertThrows(IllegalStateException.class, pane::layout);
            GraphicsContext graphics = canvas(pane).getGraphicsContext2D();
            assertTrue(graphics.getTransform().isIdentity());
            assertEquals(1, graphics.getGlobalAlpha());
        });
    }

    private static void drawFrames(Scene scene, int count) throws Exception {
        var frames = new AtomicInteger();
        Runnable counter = frames::incrementAndGet;
        run(() -> scene.addPostLayoutPulseListener(counter));
        await(count + " frames", () -> {
            Platform.requestNextPulse();
            return frames.get() >= count;
        });
        run(() -> scene.removePostLayoutPulseListener(counter));
    }

    @Test void aWindowIsRedrawnWhenResizedAndNotWhileIdle() throws Exception {
        var painter = new Recorder();
        Stage stage = on(() -> {
            Scene built = scene(1300, 650);
            controller(built).viewport().setPainter(painter);
            var window = new Stage();
            window.setScene(built);
            window.show();
            return window;
        });
        try {
            Scene scene = on(stage::getScene);
            drawFrames(scene, 5);
            int settled = on(painter.cameras::size);
            assertTrue(settled > 0, "drawn without being asked");
            drawFrames(scene, 10);
            assertEquals(settled, on(painter.cameras::size), "idle frames");

            run(() -> stage.setWidth(stage.getWidth() - 40));
            await("the redraw", () -> painter.cameras.size() > settled && scene.getWidth() < 1290);
            drawFrames(scene, 2);
            run(() -> {
                assertAligned(scene, painter, "after the resize");
                assertEachRedrawHadANewSize(painter);
            });
        } finally {
            run(stage::close);
        }
    }
}
