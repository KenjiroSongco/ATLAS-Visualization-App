package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Lane;
import atlas.road.Point;
import atlas.road.StandardUrban;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.View;
import atlas.ui.viewport.ViewportPainter;
import atlas.ui.viewport.ViewportPane;
import java.util.ArrayList;
import java.util.List;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Zooming and panning the viewport with the mouse and the keyboard, in the whole dashboard. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class NavigationUiTest {
    private static final Point ORIGIN = new Point(0, 0);
    /** As close as possible, away from the centre and from the limits. */
    private static final View CLOSE_UP = new View(4, new Point(15, -10));
    private static final PseudoClass FOCUSED = PseudoClass.getPseudoClass("focused");

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    /** Remembers the camera of every redraw. */
    private static final class Recorder implements ViewportPainter {
        final List<Camera> cameras = new ArrayList<>();

        @Override public void paint(GraphicsContext graphics, Camera camera) {
            cameras.add(camera);
        }

        Camera last() {
            return cameras.getLast();
        }
    }

    private static ViewportPane viewport(Scene scene) {
        return controller(scene).viewport();
    }

    private static View view(Scene scene) {
        return viewport(scene).view();
    }

    private static void setView(Scene scene, double zoom, Point centre) {
        viewport(scene).setView(new View(zoom, centre));
        layout(scene);
    }

    private static Recorder watchRedraws(Scene scene) {
        var recorder = new Recorder();
        viewport(scene).setPainter(recorder);
        layout(scene);
        return recorder;
    }

    /** A position in the scene, given by its distance in pixels from the middle of the viewport. */
    private static Point2D fromMiddle(Scene scene, double dx, double dy) {
        Bounds host = bounds(scene, "viewportHost");
        return new Point2D(host.getCenterX() + dx, host.getCenterY() + dy);
    }

    private static ScrollEvent wheel(
            Point2D at, double deltaY, boolean control, boolean direct, boolean inertia) {
        return new ScrollEvent(ScrollEvent.SCROLL, at.getX(), at.getY(), at.getX(), at.getY(),
                false, control, false, false, direct, inertia, 0, deltaY, 0, deltaY,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }

    private static void scroll(Scene scene, Point2D at, double deltaY) {
        Event.fireEvent(node(scene, "viewportHost"), wheel(at, deltaY, false, false, false));
    }

    private static void mouse(Scene scene, EventType<MouseEvent> type, Point2D at, MouseButton button,
            int clicks, boolean primaryDown, boolean secondaryDown, boolean still) {
        Event.fireEvent(node(scene, "viewportHost"), new MouseEvent(type, at.getX(), at.getY(),
                at.getX(), at.getY(), button, clicks, false, false, false, false,
                primaryDown, false, secondaryDown, false, false, still, null));
    }

    private static void press(Scene scene, Point2D at) {
        mouse(scene, MouseEvent.MOUSE_PRESSED, at, MouseButton.PRIMARY, 1, true, false, true);
    }

    private static void drag(Scene scene, Point2D at) {
        mouse(scene, MouseEvent.MOUSE_DRAGGED, at, MouseButton.PRIMARY, 1, true, false, false);
    }

    private static void release(Scene scene, Point2D at) {
        mouse(scene, MouseEvent.MOUSE_RELEASED, at, MouseButton.PRIMARY, 1, false, false, false);
    }

    private static void click(Scene scene, MouseButton button, int clicks, boolean still) {
        mouse(scene, MouseEvent.MOUSE_CLICKED, fromMiddle(scene, 5, 5), button, clicks, false, false, still);
    }

    /** Only the key itself. Unlike key, leaves a held transition where it is. */
    private static void strike(Scene scene, KeyCode code, boolean shift, boolean control) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(),
                    new KeyEvent(type, "", "", code, shift, control, false, false));
    }

    private static void key(Scene scene, KeyCode code, boolean shift, boolean control) {
        strike(scene, code, shift, control);
        finishTransitions(scene);
        layout(scene);
    }

    private static void key(Scene scene, KeyCode code) {
        key(scene, code, false, false);
    }

    private interface WindowTest {
        void run(Scene scene) throws Exception;
    }

    /** Focus needs a real window. */
    private static void inWindow(double width, double height, WindowTest test) throws Exception {
        run(() -> {
            Scene scene = scene(width, height);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            try {
                test.run(scene);
            } finally {
                stage.close();
            }
        });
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

    private static void assertPoint(Point expected, Point actual, String what) {
        assertEquals(expected.x(), actual.x(), 1e-6, what + " x");
        assertEquals(expected.y(), actual.y(), 1e-6, what + " y");
    }

    @Test void theWheelZoomsAtThePointer() throws Exception {
        run(() -> {
            for (double[] offset : new double[][] {{0, 0}, {250, -180}, {-290, 290}, {13, 44}}) {
                Scene scene = scene(1440, 900);
                var recorder = watchRedraws(scene);
                assertEquals(Camera.fit(recorder.last().width(), recorder.last().height()), recorder.last());
                Point2D at = fromMiddle(scene, offset[0], offset[1]);
                Point2D local = viewport(scene).sceneToLocal(at);
                Point under = recorder.last().toWorld(local.getX(), local.getY());
                double zoom = 1;
                for (double delta : new double[] {40, 40, 3, 80, -40, 12.5}) {
                    scroll(scene, at, delta);
                    layout(scene);
                    assertEquals(delta > 0, view(scene).zoom() > zoom, "direction of " + delta);
                    zoom = view(scene).zoom();
                    assertPoint(under, recorder.last().toWorld(local.getX(), local.getY()), "under the pointer");
                }
            }
        });
    }

    @Test void fineWheelStepsAddUpAndNoneOfThemJumps() throws Exception {
        run(() -> {
            Scene notch = scene(1440, 900);
            Scene fine = scene(1440, 900);
            scroll(notch, fromMiddle(notch, 100, 50), 40);
            for (int i = 0; i < 80; i++) {
                double before = view(fine).zoom();
                scroll(fine, fromMiddle(fine, 100, 50), 0.5);
                assertTrue(view(fine).zoom() / before < 1.01, "a small step");
            }
            assertEquals(view(notch).zoom(), view(fine).zoom(), 1e-9);
            assertPoint(view(notch).centre(), view(fine).centre(), "centre");
            assertTrue(view(notch).zoom() < 1.25, "one notch is moderate");

            Scene fast = scene(1440, 900);
            scroll(fast, fromMiddle(fast, 0, 0), 100_000);
            assertTrue(view(fast).zoom() < 1.5, "a huge delta counts for a limited step");
        });
    }

    @Test void theWheelIgnoresInertiaTouchModifiersAndSidewaysScrolling() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 2, new Point(5, 5));
            var recorder = watchRedraws(scene);
            View before = view(scene);
            Point2D at = fromMiddle(scene, 60, 60);
            for (ScrollEvent event : List.of(wheel(at, 40, false, false, true), wheel(at, 40, false, true, false),
                    wheel(at, 40, true, false, false), wheel(at, 0, false, false, false)))
                Event.fireEvent(node(scene, "viewportHost"), event);
            layout(scene);
            assertEquals(before, view(scene));
            assertEquals(1, recorder.cameras.size());
        });
    }

    @Test void theZoomStopsAtBothLimitsWithoutRedrawing() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var recorder = watchRedraws(scene);
            Point2D at = fromMiddle(scene, 200, 100);
            for (int i = 0; i < 30; i++) scroll(scene, at, 40);
            layout(scene);
            assertEquals(4, view(scene).zoom());
            int redraws = recorder.cameras.size();
            scroll(scene, at, 40);
            layout(scene);
            assertEquals(redraws, recorder.cameras.size(), "already closest");

            for (int i = 0; i < 30; i++) scroll(scene, fromMiddle(scene, -300, -200), -40);
            layout(scene);
            assertEquals(View.FIT, view(scene));
            assertEquals(Camera.fit(recorder.last().width(), recorder.last().height()), recorder.last());
            redraws = recorder.cameras.size();
            scroll(scene, at, -40);
            layout(scene);
            assertEquals(redraws, recorder.cameras.size(), "already fitted");
        });
    }

    @Test void draggingMovesTheDrawingWithThePointer() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 2, ORIGIN);
            var recorder = watchRedraws(scene);
            Camera before = recorder.last();
            press(scene, fromMiddle(scene, 10, 10));
            drag(scene, fromMiddle(scene, 40, -10));
            drag(scene, fromMiddle(scene, 70, -30));
            release(scene, fromMiddle(scene, 70, -30));
            layout(scene);
            assertEquals(before.screenX(0) + 60, recorder.last().screenX(0), 1e-6);
            assertEquals(before.screenY(0) - 40, recorder.last().screenY(0), 1e-6);
            assertEquals(2, recorder.cameras.size(), "one redraw for the whole gesture before a layout");
        });
    }

    @Test void aFittedViewCannotBeDragged() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var recorder = watchRedraws(scene);
            press(scene, fromMiddle(scene, 0, 0));
            drag(scene, fromMiddle(scene, 200, 100));
            release(scene, fromMiddle(scene, 200, 100));
            layout(scene);
            assertEquals(View.FIT, view(scene));
            assertEquals(1, recorder.cameras.size());
        });
    }

    @Test void draggingStopsAtTheEdgeOfTheFittedView() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 4, ORIGIN);
            press(scene, fromMiddle(scene, 0, 0));
            drag(scene, fromMiddle(scene, 5000, -5000));
            assertPoint(new Point(-22.5, 22.5), view(scene).centre(), "centre");
        });
    }

    @Test void aDragNeverOutlivesTheButton() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 2, ORIGIN);
            View before = view(scene);
            Point2D from = fromMiddle(scene, 0, 0);
            Point2D to = fromMiddle(scene, 50, 50);

            drag(scene, to);
            assertEquals(before, view(scene), "never pressed here");

            press(scene, from);
            release(scene, from);
            drag(scene, to);
            assertEquals(before, view(scene), "released");

            // The release got lost, and now another button is dragged.
            press(scene, from);
            mouse(scene, MouseEvent.MOUSE_DRAGGED, to, MouseButton.SECONDARY, 1, false, true, false);
            drag(scene, to);
            assertEquals(before, view(scene), "release lost");

            mouse(scene, MouseEvent.MOUSE_PRESSED, from, MouseButton.SECONDARY, 1, false, true, true);
            mouse(scene, MouseEvent.MOUSE_DRAGGED, to, MouseButton.SECONDARY, 1, false, true, false);
            assertEquals(before, view(scene), "only the primary button pans");
        });
    }

    @Test void aPanelMovingTheViewportDoesNotCountAsDragging() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 2, new Point(3, 3));
            View before = view(scene);
            Point2D at = fromMiddle(scene, 100, 0);
            press(scene, at);
            fire(scene, "controlsToggle");
            hold(scene, controller(scene).controlsTransition(), 125);
            drag(scene, at);
            assertEquals(before, view(scene), "the pointer did not move");
            Camera camera = before.camera(viewport(scene).getWidth(), viewport(scene).getHeight());
            drag(scene, at.add(12, 0));
            assertEquals(3 - 12 / camera.pixelsPerMetre(), view(scene).centre().x(), 1e-6);
        });
    }

    @Test void onlyAStillPrimaryDoubleClickResets() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 3, new Point(9, -9));
            View zoomed = view(scene);
            click(scene, MouseButton.PRIMARY, 1, true);
            click(scene, MouseButton.SECONDARY, 2, true);
            click(scene, MouseButton.PRIMARY, 2, false);
            assertEquals(zoomed, view(scene));
            click(scene, MouseButton.PRIMARY, 2, true);
            assertEquals(View.FIT, view(scene));
        });
    }

    @Test void theViewIsKeptWhilePanelsMoveAndTheWindowIsResized() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            setView(scene, 3, new Point(-12, 7));
            View chosen = view(scene);
            var recorder = watchRedraws(scene);
            fire(scene, "controlsToggle");
            fire(scene, "analyticsToggle");
            for (double millis : new double[] {25, 125, 225, 250}) {
                hold(scene, controller(scene).controlsTransition(), millis);
                hold(scene, controller(scene).analyticsTransition(), millis);
                assertShows(scene, chosen, recorder, millis + " ms");
            }
            for (double[] size : new double[][] {{1280, 700}, {853, 400}, {1920, 1000}, {1440, 900}}) {
                resize(scene, size[0], size[1]);
                assertShows(scene, chosen, recorder, (int) size[0] + " wide");
            }
            for (int i = 1; i < recorder.cameras.size(); i++)
                assertNotEquals(recorder.cameras.get(i - 1), recorder.cameras.get(i), "redraw " + i);
        });
    }

    private static void assertShows(Scene scene, View chosen, Recorder recorder, String what) {
        assertEquals(chosen, view(scene), what);
        assertEquals(chosen.camera(viewport(scene).getWidth(), viewport(scene).getHeight()),
                recorder.last(), what);
        assertEquals(bounds(scene, "viewportHost").getWidth(), recorder.last().width(), 1, what);
    }

    private static void tabToViewport(Scene scene, String what) {
        node(scene, "controlsToggle").requestFocus();
        for (int i = 0; i < 5 && !"viewportHost".equals(scene.getFocusOwner().getId()); i++)
            key(scene, KeyCode.TAB);
        assertEquals("viewportHost", scene.getFocusOwner().getId(), what + " reached with Tab");
    }

    /** Bit 0 opens the Control Panel and bit 1 Analytics. */
    @ParameterizedTest(name = "panels {0}")
    @ValueSource(ints = {0, 1, 2, 3})
    void everyDensityKeepsTheViewAndLetsItBeMovedAndReset(int panels) throws Exception {
        inWindow(1280, 700, scene -> {
            controller(scene).panels().controlsOpenProperty().set((panels & 1) == 1);
            controller(scene).panels().analyticsOpenProperty().set(panels >= 2);
            finishTransitions(scene);
            var recorder = watchRedraws(scene);
            tabToViewport(scene, "at first");
            for (View chosen : List.of(View.FIT, CLOSE_UP)) {
                viewport(scene).setView(chosen);
                // Regular, compact, constrained and back.
                for (double[] size : new double[][] {{1440, 900}, {1280, 700}, {1008, 488}, {1440, 900}}) {
                    String what = chosen.zoom() + "x at " + (int) size[0];
                    resize(scene, size[0], size[1]);
                    assertShows(scene, chosen, recorder, what);
                    assertEquals("viewportHost", scene.getFocusOwner().getId(), what + " keeps the focus");

                    double edge = 30 - 30 / chosen.zoom();
                    press(scene, fromMiddle(scene, 0, 0));
                    drag(scene, fromMiddle(scene, 10_000, 10_000));
                    assertPoint(new Point(-edge, -edge), view(scene).centre(), what + " north-west");
                    drag(scene, fromMiddle(scene, -10_000, -10_000));
                    assertPoint(new Point(edge, edge), view(scene).centre(), what + " south-east");
                    release(scene, fromMiddle(scene, -10_000, -10_000));

                    key(scene, KeyCode.DIGIT0);
                    assertShows(scene, View.FIT, recorder, what + " reset");
                    tabToViewport(scene, what);
                    setView(scene, chosen.zoom(), chosen.centre());
                }
            }
        });
    }

    @Test void aDragCarriesOnWhenTheWindowIsResized() throws Exception {
        inWindow(1280, 700, scene -> {
            Node host = node(scene, "viewportHost");
            host.requestFocus();
            viewport(scene).setView(CLOSE_UP);
            var recorder = watchRedraws(scene);
            Point2D at = fromMiddle(scene, 60, 0);
            press(scene, at);
            for (double[] size : new double[][] {{1008, 488}, {1440, 900}, {1280, 700}}) {
                String what = (int) size[0] + " wide";
                View before = view(scene);
                resize(scene, size[0], size[1]);
                assertShows(scene, before, recorder, what);
                drag(scene, at);
                assertEquals(before, view(scene), what + ", the pointer did not move");

                double scale = recorder.last().pixelsPerMetre();
                at = at.add(12, -6);
                drag(scene, at);
                layout(scene);
                assertPoint(new Point(before.centre().x() - 12 / scale, before.centre().y() + 6 / scale),
                        view(scene).centre(), what);
                assertShows(scene, view(scene), recorder, what + " dragged");
                assertSame(host, scene.getFocusOwner(), what);
            }
            View last = view(scene);
            release(scene, at);
            drag(scene, at.add(50, 50));
            assertEquals(last, view(scene), "released");
        });
    }

    @Test void navigationWorksWhileAnalyticsMovesAndTheWindowIsResized() throws Exception {
        inWindow(1280, 700, scene -> {
            Node host = node(scene, "viewportHost");
            host.requestFocus();
            var recorder = watchRedraws(scene);
            var transition = controller(scene).analyticsTransition();
            for (boolean opening : new boolean[] {true, false}) {
                fire(scene, "analyticsToggle");
                // Time on the timeline, then the window size.
                for (double[] step : new double[][] {{25, 1280, 700}, {125, 1008, 488}, {225, 1440, 900}}) {
                    String what = (opening ? "opening " : "closing ") + step[0] + " ms";
                    viewport(scene).setView(CLOSE_UP);
                    hold(scene, transition, step[0]);
                    resize(scene, step[1], step[2]);
                    double progress = transition.progressProperty().get();
                    assertTrue(progress > 0 && progress < 1, what + " is midway");
                    assertShows(scene, CLOSE_UP, recorder, what);

                    Point2D at = fromMiddle(scene, 40, -20);
                    Point2D local = viewport(scene).sceneToLocal(at);
                    Point under = recorder.last().toWorld(local.getX(), local.getY());
                    scroll(scene, at, -40);
                    layout(scene);
                    assertTrue(view(scene).zoom() < CLOSE_UP.zoom(), what + " zoomed out");
                    assertPoint(under, recorder.last().toWorld(local.getX(), local.getY()), what + " wheel");

                    // An arrow key pans by a tenth of what the shorter side shows.
                    Point centre = view(scene).centre();
                    strike(scene, KeyCode.RIGHT, false, false);
                    assertPoint(new Point(centre.x() + 6 / view(scene).zoom(), centre.y()),
                            view(scene).centre(), what + " key");

                    centre = view(scene).centre();
                    double scale = recorder.last().pixelsPerMetre();
                    press(scene, at);
                    drag(scene, at.add(12, -6));
                    release(scene, at.add(12, -6));
                    assertPoint(new Point(centre.x() - 12 / scale, centre.y() + 6 / scale),
                            view(scene).centre(), what + " drag");
                    layout(scene);
                    assertShows(scene, view(scene), recorder, what + " navigated");
                    assertEquals(progress, transition.progressProperty().get(), what + " still held");
                    assertSame(host, scene.getFocusOwner(), what);
                }
                View last = view(scene);
                transition.animation().play();
                finishTransitions(scene);
                layout(scene);
                assertEquals(opening, node(scene, "analyticsStudio").isVisible());
                assertShows(scene, last, recorder, "settled");
                assertSame(host, scene.getFocusOwner(), "settled");
            }
        });
    }

    @Test void changesAreDrawnOncePerLayoutAndOnlyIfTheyLast() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var recorder = watchRedraws(scene);
            for (int i = 0; i < 5; i++) scroll(scene, fromMiddle(scene, 40, 40), 20);
            press(scene, fromMiddle(scene, 0, 0));
            for (int i = 1; i <= 5; i++) drag(scene, fromMiddle(scene, 4 * i, 0));
            release(scene, fromMiddle(scene, 20, 0));
            assertEquals(1, recorder.cameras.size(), "waits for the layout");
            layout(scene);
            assertEquals(2, recorder.cameras.size());

            View shown = view(scene);
            viewport(scene).setView(View.FIT);
            viewport(scene).setView(shown);
            for (int i = 0; i < 5; i++) {
                viewport(scene).requestLayout();
                layout(scene);
            }
            assertEquals(2, recorder.cameras.size(), "nothing changed in the end");
        });
    }

    @Test void theMouseNeverTakesTheFocus() throws Exception {
        inWindow(1280, 700, scene -> {
            for (String id : List.of("analyticsToggle", "viewportHost")) {
                Node focused = node(scene, id);
                focused.requestFocus();
                scroll(scene, fromMiddle(scene, 30, 30), 80);
                press(scene, fromMiddle(scene, 0, 0));
                drag(scene, fromMiddle(scene, 20, 20));
                release(scene, fromMiddle(scene, 20, 20));
                click(scene, MouseButton.PRIMARY, 1, true);
                assertNotEquals(View.FIT, view(scene), "the mouse did something");
                click(scene, MouseButton.PRIMARY, 2, true);
                assertSame(focused, scene.getFocusOwner());
            }
        });
    }

    @Test void arrowsPanTheFocusedViewportAndKeepTheFocus() throws Exception {
        inWindow(1280, 700, scene -> {
            node(scene, "viewportHost").requestFocus();
            // A tenth of the 30 m that a zoom of 2 shows on the shorter side.
            for (Object[] row : new Object[][] {
                    {KeyCode.LEFT, -3, 0}, {KeyCode.RIGHT, 3, 0}, {KeyCode.UP, 0, -3}, {KeyCode.DOWN, 0, 3},
                    {KeyCode.KP_LEFT, -3, 0}, {KeyCode.KP_RIGHT, 3, 0},
                    {KeyCode.KP_UP, 0, -3}, {KeyCode.KP_DOWN, 0, 3}}) {
                var code = (KeyCode) row[0];
                setView(scene, 2, ORIGIN);
                key(scene, code);
                assertPoint(new Point((int) row[1], (int) row[2]), view(scene).centre(), code + "");
                for (int i = 0; i < 5; i++) key(scene, code);
                assertPoint(new Point((int) row[1] * 5, (int) row[2] * 5), view(scene).centre(), code + " limit");
                setView(scene, 1, ORIGIN);
                key(scene, code);
                assertEquals(View.FIT, view(scene), code + " when fitted");
                assertEquals("viewportHost", scene.getFocusOwner().getId(), code + " keeps the focus");
            }
        });
    }

    @Test void plusMinusAndZeroZoomAtTheCentreAndReset() throws Exception {
        inWindow(1280, 700, scene -> {
            node(scene, "viewportHost").requestFocus();
            Point centre = new Point(6, -4);
            for (KeyCode code : List.of(KeyCode.PLUS, KeyCode.EQUALS, KeyCode.ADD)) {
                setView(scene, 2, centre);
                key(scene, code);
                assertEquals(2.5, view(scene).zoom(), 1e-9, code + "");
                assertPoint(centre, view(scene).centre(), code + "");
            }
            for (KeyCode code : List.of(KeyCode.MINUS, KeyCode.SUBTRACT)) {
                setView(scene, 2.5, centre);
                key(scene, code);
                assertEquals(2, view(scene).zoom(), 1e-9, code + "");
                assertPoint(centre, view(scene).centre(), code + "");
            }
            for (KeyCode code : List.of(KeyCode.DIGIT0, KeyCode.NUMPAD0)) {
                setView(scene, 2.5, centre);
                key(scene, code);
                assertEquals(View.FIT, view(scene), code + "");
            }
            key(scene, KeyCode.EQUALS, true, false);
            assertEquals(1.25, view(scene).zoom(), 1e-9, "Shift+= is plus on many keyboards");
        });
    }

    @Test void theKeysBelongToTheFocusedControlAndShortcutsStillWork() throws Exception {
        inWindow(1280, 700, scene -> {
            node(scene, "analyticsToggle").requestFocus();
            setView(scene, 2, new Point(4, 4));
            View before = view(scene);
            for (KeyCode code : List.of(KeyCode.PLUS, KeyCode.SUBTRACT, KeyCode.DIGIT0)) key(scene, code);
            assertEquals(before, view(scene), "the viewport is not focused");

            node(scene, "viewportHost").requestFocus();
            for (KeyCode code : List.of(KeyCode.DIGIT0, KeyCode.PLUS, KeyCode.LEFT)) {
                node(scene, "viewportHost").requestFocus();
                key(scene, code, false, true);
                assertEquals(before, view(scene), "Ctrl+" + code);
            }
            node(scene, "viewportHost").requestFocus();
            key(scene, KeyCode.DIGIT1, false, true);
            key(scene, KeyCode.DIGIT2, false, true);
            assertTrue(controller(scene).panels().controlsOpenProperty().get());
            assertTrue(controller(scene).panels().analyticsOpenProperty().get());
            assertEquals("viewportHost", scene.getFocusOwner().getId());
            assertEquals(before, view(scene));
        });
    }

    @Test void tabPassesThroughTheViewportOnItsWayToTheSidebar() throws Exception {
        inWindow(1008, 488, scene -> {
            node(scene, "analyticsToggle").requestFocus();
            key(scene, KeyCode.TAB);
            assertEquals("viewportHost", scene.getFocusOwner().getId());
            key(scene, KeyCode.PLUS);
            key(scene, KeyCode.RIGHT);
            key(scene, KeyCode.TAB);
            assertEquals("statusSidebar", scene.getFocusOwner().getId());
            key(scene, KeyCode.TAB, true, false);
            assertEquals("viewportHost", scene.getFocusOwner().getId());
            key(scene, KeyCode.TAB, true, false);
            assertEquals("analyticsToggle", scene.getFocusOwner().getId());
        });
    }

    @Test void theWheelStillScrollsAPanelAndLeavesTheViewAlone() throws Exception {
        run(() -> {
            Scene scene = scene(1008, 488);
            fire(scene, "controlsToggle");
            finishTransitions(scene);
            setView(scene, 2, new Point(4, 4));
            View before = view(scene);
            var panel = (ScrollPane) node(scene, "controlPanel");
            Bounds area = bounds(scene, "controlPanel");
            Event.fireEvent(panel.getContent(), wheel(
                    new Point2D(area.getCenterX(), area.getCenterY()), -40, false, false, false));
            layout(scene);
            assertTrue(panel.getVvalue() > 0, "the panel scrolled");
            assertEquals(before, view(scene));
        });
    }

    private static boolean hasRing(Region host) {
        return host.getBorder() != null && !host.getBorder().getStrokes().isEmpty();
    }

    @Test void theRingShowsForTheKeyboardOnlyAndMovesNothing() throws Exception {
        inWindow(1280, 700, scene -> {
            var host = (Region) node(scene, "viewportHost");
            var recorder = watchRedraws(scene);
            Bounds before = bounds(scene, "viewportHost");
            Bounds drawing = viewport(scene).localToScene(viewport(scene).getLayoutBounds());
            assertFalse(hasRing(host));

            node(scene, "analyticsToggle").requestFocus();
            key(scene, KeyCode.TAB);
            assertSame(host, scene.getFocusOwner());
            // Windows may refuse a test window the foreground, so stand in for that part only.
            host.pseudoClassStateChanged(FOCUSED, true);
            layout(scene);
            assertTrue(hasRing(host));
            var stroke = host.getBorder().getStrokes().get(0);
            assertEquals(Color.web("#1F5FBF"), stroke.getTopStroke());
            assertEquals(2, stroke.getWidths().getTop());
            assertEquals(-4, stroke.getInsets().getTop(), "leaves a 2px gap");
            assertEquals(18, stroke.getRadii().getTopLeftHorizontalRadius(), "parallel to the corner");
            assertEquals(before, bounds(scene, "viewportHost"));
            assertEquals(drawing, viewport(scene).localToScene(viewport(scene).getLayoutBounds()));

            press(scene, fromMiddle(scene, 0, 0));
            release(scene, fromMiddle(scene, 0, 0));
            layout(scene);
            assertFalse(hasRing(host), "no ring after the mouse");
            assertEquals(1, recorder.cameras.size(), "the ring redraws nothing");
        });
    }

    @Test void assistiveTechnologyHearsWhatItIsAndHowToUseIt() throws Exception {
        run(() -> {
            Node host = node(scene(1440, 900), "viewportHost");
            assertTrue(host.isFocusTraversable());
            assertEquals("Intersection view", host.getAccessibleText());
            for (String word : List.of("Arrow", "Plus", "minus", "Zero", "wheel", "drag", "double-click"))
                assertTrue(host.getAccessibleHelp().contains(word), word);
        });
    }

    private static Color colorAt(Image image, Camera camera, Point world) {
        return image.getPixelReader().getColor(
                (int) camera.screenX(world.x()), (int) camera.screenY(world.y()));
    }

    /** The real drawing, close up on each arm: lanes, separators and stop bars are where they belong. */
    @Test void theLanesLineUpWithTheRoadWhenZoomedIn() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            for (double zoom : new double[] {2, 4})
                for (Approach approach : Approach.values()) {
                    setView(scene, zoom, approach.pointAt(15, 0));
                    var parameters = new SnapshotParameters();
                    parameters.setFill(Color.TRANSPARENT);
                    Image image = viewport(scene).snapshot(parameters, null);
                    Camera camera = view(scene).camera(viewport(scene).getWidth(), viewport(scene).getHeight());
                    String what = approach + " at " + zoom + "x ";

                    Color asphalt = colorAt(image, camera, approach.pointAt(15.25, -3));
                    assertTrue(asphalt.getBrightness() < 0.45, what + "asphalt " + asphalt);
                    for (Lane lane : StandardUrban.GEOMETRY.lanes(approach))
                        for (double distance : new double[] {16.5, 18.5, 21})
                            assertEquals(asphalt, colorAt(image, camera, lane.centreAt(distance)), what + lane);
                    for (Point marking : List.of(approach.pointAt(15.25, 3), approach.pointAt(18.5, 0),
                            approach.pointAt(18.5, 3.5), approach.pointAt(18.5, -3.5)))
                        assertTrue(colorAt(image, camera, marking).getBrightness() > 0.85, what + marking);
                }
        });
    }
}
