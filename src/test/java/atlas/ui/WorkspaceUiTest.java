package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Point;
import atlas.road.RoadPreset;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.Replay;
import atlas.simulation.SignalStatus;
import atlas.simulation.T12Demo;
import atlas.simulation.TrafficAnalytics;
import atlas.simulation.Vehicle;
import atlas.simulation.VehiclePreset;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.TrafficPainter;
import atlas.ui.viewport.View;
import atlas.ui.viewport.ViewportPane;
import atlas.ui.viewport.WorkspaceOverlay;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Labeled;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The workspace: marks, selection and following (M5.9-A01), and going back in a run (M5.9-A02). */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class WorkspaceUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots", "m59-workspace");
    private static final long SECOND = 1_000_000_000L;
    private static final String HINT = "Click a vehicle to inspect it";

    private enum Kind { T12, ADVANCED, SINGLE, FIXED, ADAPTIVE }

    /** What a moment of a run looks like. */
    private record Seen(long nanos, State state, List<Vehicle> vehicles, SignalStatus signal,
            Optional<TrafficAnalytics> analytics, List<String> labels) {}

    @BeforeAll static void start() throws Exception {
        Files.createDirectories(SHOTS);
        Fx.start();
    }

    private static void press(Scene scene, String... ids) {
        for (String id : ids) {
            fire(scene, id);
            finishTransitions(scene);
            layout(scene);
        }
    }

    private static void panels(Scene scene, boolean controls, boolean analytics) {
        controller(scene).panels().controlsOpenProperty().set(controls);
        controller(scene).panels().analyticsOpenProperty().set(analytics);
        finishTransitions(scene);
        layout(scene);
    }

    /** Playing from the start with the workspace on. */
    private static Scene playing(Kind kind) throws Exception {
        Scene scene = scene(1010, 490);
        switch (kind) {
            case T12 -> press(scene, "playButton");
            case ADVANCED -> press(scene, "roadLayouts", "playButton");
            default -> press(scene, "roadEditorToggle", "applyRoadButton", "runButton");
        }
        if (kind == Kind.FIXED || kind == Kind.ADAPTIVE) press(scene, "cycles-" + kind, "playButton");
        press(scene, "workspaceToggle");
        return scene;
    }

    /** T12, paused at a time, with the workspace on. */
    private static Scene t12At(double seconds) throws Exception {
        Scene scene = playing(Kind.T12);
        demo(scene).elapsed(Math.round(seconds * SECOND));
        demo(scene).pause();
        layout(scene);
        return scene;
    }

    private static TrafficDemo demo(Scene scene) {
        return controller(scene).demo();
    }

    private static DemoPlayback playback(Scene scene) {
        return demo(scene).playback();
    }

    private static ViewportPane viewport(Scene scene) {
        return controller(scene).viewport();
    }

    private static Slider slider(Scene scene) {
        return (Slider) node(scene, "historySlider");
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static boolean isOn(Scene scene, String id) {
        return ((ToggleButton) node(scene, id)).isSelected();
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent()) if (!at.isVisible()) return false;
        return true;
    }

    private static Seen look(Scene scene) {
        layout(scene);
        List<String> labels = new ArrayList<>();
        for (String id : List.of("timeLabel", "modeLabel", "noteLabel", "countdownLabel", "phaseStatusLabel",
                "analyticsTime", "throughputLabel"))
            if (scene.lookup("#" + id) instanceof Labeled label) labels.add(label.getText());
        DemoPlayback playback = playback(scene);
        return new Seen(playback.nanos(), playback.state(), playback.vehicles(), playback.signal(),
                playback.analytics(), labels);
    }

    private static void awaitReplay(Scene scene) throws Exception {
        await("the replay", () -> !demo(scene).isSeeking());
        run(() -> assertFalse(demo(scene).seekFailed()));
    }

    private static void mouse(Node target, EventType<MouseEvent> type, Point2D at, boolean down) {
        Event.fireEvent(target, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(),
                MouseButton.PRIMARY, 1, false, false, false, false, down, false, false, false, false,
                type != MouseEvent.MOUSE_DRAGGED, null));
    }

    private static void key(Node target, KeyCode code, boolean control) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(target, new KeyEvent(type, "", "", code, false, control, false, false));
    }

    private static int[] pixels(Scene scene, Bounds area) {
        layout(scene);
        var image = scene.snapshot(null);
        int width = (int) area.getWidth();
        int height = (int) area.getHeight();
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                pixels[y * width + x] = image.getPixelReader()
                        .getArgb((int) area.getMinX() + x, (int) area.getMinY() + y);
        return pixels;
    }

    private static int[] road(Scene scene) {
        return pixels(scene, bounds(scene, "viewportHost"));
    }

    private static void save(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++) copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name + ".png").toFile());
    }

    // The switch

    @Test void theWorkspaceWaitsForTrafficAndLeavesNoTrace() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            assertTrue(node(scene, "workspaceToggle").isDisabled(), "there is nothing to inspect yet");
            assertNull(scene.lookup("#historySlider"), "not even loaded");
            press(scene, "playButton");
            demo(scene).elapsed(20 * SECOND);
            demo(scene).pause();
            Bounds all = scene.getRoot().getLayoutBounds();
            int[] before = pixels(scene, all);
            int[] road = road(scene);
            press(scene, "workspaceToggle");
            assertTrue(onScreen(node(scene, "historySlider")) && onScreen(node(scene, "gridToggle")));
            assertFalse(onScreen(node(scene, "noteLabel")));
            assertArrayEquals(road, road(scene), "the traffic looks the same until something is marked");
            press(scene, "workspaceToggle");
            assertFalse(onScreen(node(scene, "historySlider")) || onScreen(node(scene, "gridToggle")));
            assertArrayEquals(before, pixels(scene, all));
        });
    }

    // Going back, M5.9-A02

    @ParameterizedTest
    @EnumSource(Kind.class)
    void everyKindOfPlaybackGoesBackAndReturnsToTheLatestTime(Kind kind) throws Exception {
        Scene scene = on(() -> playing(kind));
        long early = 50 * SECOND + 300_000_001;
        Seen[] seen = new Seen[2];
        run(() -> {
            panels(scene, false, true);
            demo(scene).elapsed(early);
            demo(scene).pause();
            seen[0] = look(scene);
            demo(scene).togglePlay();
            demo(scene).elapsed(150 * SECOND);
            demo(scene).pause();
            seen[1] = look(scene);
            assertEquals(early, seen[0].nanos());
            boolean repeats = kind == Kind.FIXED || kind == Kind.ADAPTIVE;
            assertEquals(repeats ? State.PAUSED : State.COMPLETE, seen[1].state());
            assertEquals(seen[1].nanos() / 1e9, slider(scene).getMax(), "all cycles and holds");
            slider(scene).setValue(early / 1e9);
            assertTrue(demo(scene).isSeeking());
            assertEquals(seen[1].vehicles(), playback(scene).vehicles(), "until the replay is ready");
        });
        awaitReplay(scene);
        run(() -> {
            assertEquals(seen[0], look(scene));
            assertEquals(seen[1].nanos(), playback(scene).recordedNanos());
            assertTrue(text(scene, "historyLabel").startsWith("Run 50.30 of "), text(scene, "historyLabel"));
            fire(scene, "latestButton");
        });
        awaitReplay(scene);
        run(() -> {
            assertEquals(seen[1], look(scene));
            assertEquals(slider(scene).getMax(), slider(scene).getValue());
        });
    }

    @Test void draggingPausesAndPreviewsAndGoesThereOnRelease() throws Exception {
        Scene scene = on(() -> playing(Kind.T12));
        double[] chosen = new double[1];
        run(() -> {
            demo(scene).elapsed(80 * SECOND);
            layout(scene);
            Node track = slider(scene).lookup(".track");
            Bounds box = track.localToScene(track.getLayoutBounds());
            var quarter = new Point2D(box.getMinX() + box.getWidth() / 4, box.getCenterY());
            var middle = new Point2D(box.getCenterX(), box.getCenterY());
            mouse(track, MouseEvent.MOUSE_PRESSED, quarter, true);
            assertEquals(State.PAUSED, playback(scene).state(), "as the drag starts");
            assertEquals(20, slider(scene).getValue(), 1.5);
            assertTrue(text(scene, "historyLabel").matches("Go to \\d+\\.\\d\\d of 80\\.00 s"));
            mouse(track, MouseEvent.MOUSE_DRAGGED, middle, true);
            chosen[0] = slider(scene).getValue();
            assertEquals(40, chosen[0], 1.5);
            assertFalse(demo(scene).isSeeking(), "not before the release");
            assertEquals(80 * SECOND, playback(scene).nanos());
            mouse(track, MouseEvent.MOUSE_RELEASED, middle, false);
            assertTrue(demo(scene).isSeeking());
            assertTrue(text(scene, "historyLabel").startsWith("Replaying to "));
        });
        awaitReplay(scene);
        run(() -> assertEquals(Math.round(chosen[0] * SECOND), playback(scene).nanos()));
    }

    @Test void theKeyboardMovesBySecondsPagesAndToBothEnds() throws Exception {
        Scene scene = on(() -> t12At(60));
        KeyCode[][] keys = {{KeyCode.LEFT, KeyCode.LEFT}, {KeyCode.PAGE_DOWN}, {KeyCode.RIGHT}, {KeyCode.HOME},
                {KeyCode.PAGE_UP}, {KeyCode.END}};
        long[] seconds = {58, 48, 49, 0, 10, 60};
        for (int i = 0; i < keys.length; i++) {
            KeyCode[] struck = keys[i];
            run(() -> {
                for (KeyCode code : struck) key(slider(scene), code, false);
            });
            awaitReplay(scene);
            long expected = seconds[i] * SECOND;
            run(() -> assertEquals(expected, playback(scene).nanos(), List.of(struck).toString()));
        }
    }

    /** Lets the first replay wait for a latch, and remembers it. */
    private static AtomicReference<Replay> holdUp(Scene scene, CountDownLatch gate) {
        var held = new AtomicReference<Replay>();
        demo(scene).setReplayer(replay -> {
            if (held.compareAndSet(null, replay)) {
                try {
                    assertTrue(gate.await(20, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
            TrafficDemo.finish(replay);
        });
        return held;
    }

    @ParameterizedTest
    @ValueSource(strings = {"playButton", "restartButton", "stepButton", "nextPhaseButton", "roadLayouts",
        "roadEditorToggle", "workspaceToggle", "window", "another time"})
    void anythingNewerCancelsAReplay(String action) throws Exception {
        Scene scene = on(() -> t12At(60));
        var gate = new CountDownLatch(1);
        try {
            AtomicReference<Replay> held = on(() -> {
                var first = holdUp(scene, gate);
                demo(scene).seek(20 * SECOND);
                return first;
            });
            await("the worker", () -> held.get() != null);
            long after = on(() -> {
                assertEquals(60 * SECOND, playback(scene).nanos(), "still on screen");
                switch (action) {
                    case "window" -> demo(scene).setWindowShowing(false);
                    case "another time" -> demo(scene).seek(30 * SECOND);
                    default -> press(scene, action);
                }
                assertTrue(held.get().cancelled());
                assertEquals(action.equals("another time"), demo(scene).isSeeking());
                return action.equals("another time") ? 30 * SECOND : playback(scene).nanos();
            });
            gate.countDown();
            awaitReplay(scene);
            run(() -> assertEquals(after, playback(scene).nanos()));
        } finally {
            gate.countDown();
        }
    }

    @Test void theSpeedCanChangeWhileAReplayIsOnItsWay() throws Exception {
        Scene scene = on(() -> t12At(60));
        var gate = new CountDownLatch(1);
        try {
            run(() -> {
                holdUp(scene, gate);
                demo(scene).seek(20 * SECOND);
                press(scene, "speedButton");
                assertEquals("Replaying to 20.00 of 60.00 s", text(scene, "historyLabel"));
            });
        } finally {
            gate.countDown();
        }
        awaitReplay(scene);
        run(() -> {
            assertEquals(20 * SECOND, playback(scene).nanos());
            assertEquals(2, playback(scene).speed());
        });
    }

    @Test void aFailedReplayIsReportedAndCanBeRepeated() throws Exception {
        Scene scene = on(() -> t12At(60));
        run(() -> {
            demo(scene).setReplayer(replay -> {
                throw new IllegalStateException("made to fail by a test");
            });
            demo(scene).seek(20 * SECOND);
        });
        await("the failure", () -> !demo(scene).isSeeking());
        run(() -> {
            assertEquals("Replay failed. Try again.", text(scene, "historyLabel"));
            assertEquals(60 * SECOND, playback(scene).nanos());
            assertEquals(60, slider(scene).getValue(), "where the traffic is");
            demo(scene).setReplayer(TrafficDemo::finish);
            demo(scene).seek(20 * SECOND);
        });
        awaitReplay(scene);
        run(() -> assertEquals("Run 20.00 of 60.00 s", text(scene, "historyLabel")));
    }

    @Test void aNewStartHasNoHistory() throws Exception {
        run(() -> {
            Scene scene = t12At(60);
            press(scene, "restartButton");
            assertTrue(slider(scene).isDisabled() && node(scene, "latestButton").isDisabled());
            assertEquals("Run 0.00 of 0.00 s", text(scene, "historyLabel"));
            press(scene, "stepButton");
            assertFalse(slider(scene).isDisabled());
            assertEquals(1, slider(scene).getValue());
        });
    }

    // Marks, M5.9-A01

    /** Resizing the canvas may round a colour differently, by one step of a channel. */
    private static void assertSameButForRounding(int[] expected, int[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++)
            for (int shift = 0; shift < 32; shift += 8) {
                int difference = (expected[i] >>> shift & 0xff) - (actual[i] >>> shift & 0xff);
                if (Math.abs(difference) > 1) fail("pixel " + i + " was " + Integer.toHexString(expected[i])
                        + " and is " + Integer.toHexString(actual[i]));
            }
    }

    @ParameterizedTest
    @ValueSource(strings = {"gridToggle", "slowToggle", "boundsToggle"})
    void marksAreDrawnOnlyWhileTheyAreOn(String toggle) throws Exception {
        run(() -> {
            Scene scene = t12At(20);
            int[] plain = road(scene);
            press(scene, toggle);
            assertFalse(java.util.Arrays.equals(plain, road(scene)));
            press(scene, toggle);
            assertArrayEquals(plain, road(scene));
            press(scene, toggle, "cleanToggle"); // which makes the viewport wider for a while
            assertFalse(onScreen(node(scene, "statusSidebar")));
            assertTrue(node(scene, toggle).isDisabled());
            press(scene, "cleanToggle", toggle);
            assertTrue(onScreen(node(scene, "statusSidebar")));
            assertSameButForRounding(plain, road(scene));
        });
    }

    /** With the longest scales, and as close as a 4K screen gets. */
    @ParameterizedTest
    @ValueSource(doubles = {3.6, 7.2, 14.4, 72, 100, 144})
    void theScaleAndItsTextStayInTheLegend(double pixelsPerMetre) throws Exception {
        run(() -> {
            var overlay = new WorkspaceOverlay();
            overlay.setGrid(true);
            var canvas = new Canvas(300, 200);
            overlay.paint(canvas.getGraphicsContext2D(), new Camera(300, 200, new Point(0, 0), pixelsPerMetre));
            var image = canvas.snapshot(null, null);
            int legendEnd = 12 + 172;
            boolean written = false;
            for (int y = 160; y < 188; y++)
                for (int x = 104; x < 300; x++) {
                    boolean dark = image.getPixelReader().getColor(x, y).getBrightness() < 0.6; // no grid line is
                    if (x < legendEnd) written |= dark;
                    else assertFalse(dark, "beyond the legend at " + x + ", " + y);
                }
            assertTrue(written, "the text is where it is looked for");
        });
    }

    @Test void theSidebarComesBackWithoutTheWorkspace() throws Exception {
        run(() -> {
            Scene scene = t12At(20);
            press(scene, "cleanToggle", "workspaceToggle");
            assertTrue(onScreen(node(scene, "statusSidebar")));
            press(scene, "workspaceToggle");
            assertFalse(onScreen(node(scene, "statusSidebar")));
            press(scene, "roadEditorToggle");
            assertFalse(onScreen(node(scene, "statusSidebar")), "the editor has its own");
        });
    }

    // Vehicles, M5.9-A01

    /** The camera in metres of the road that is run. */
    private static Camera camera(Scene scene) {
        Camera camera = viewport(scene).camera();
        var scenario = demo(scene).scenario();
        return scenario == null ? camera : new TrafficPainter(scenario, List::of, () -> null).camera(camera);
    }

    private static void click(Scene scene, Point world) {
        Camera camera = camera(scene);
        Point2D at = viewport(scene).localToScene(camera.screenX(world.x()), camera.screenY(world.y()));
        mouse(node(scene, "viewportHost"), MouseEvent.MOUSE_CLICKED, at, false);
        layout(scene);
    }

    private static Vehicle vehicle(Scene scene, int id) {
        return playback(scene).vehicles().stream().filter(each -> each.id() == id).findFirst().orElseThrow();
    }

    private static Vehicle byDistance(Scene scene, boolean nearest) {
        Comparator<Vehicle> order = Comparator.comparingDouble(
                vehicle -> Math.hypot(vehicle.centre().x(), vehicle.centre().y()));
        return playback(scene).vehicles().stream().min(nearest ? order : order.reversed()).orElseThrow();
    }

    /** With the keyboard's buttons, as it may be out of sight. */
    private static void select(Scene scene, int id) {
        for (int i = 0; i <= playback(scene).vehicles().size(); i++) {
            press(scene, "nextVehicle");
            if (text(scene, "vehicleLabel").contains(" " + id + " from ")) return;
        }
        fail("vehicle " + id + " cannot be reached");
    }

    private static void assertInTheMiddle(Scene scene, int id) {
        assertTrue(viewport(scene).isTracking() && isOn(scene, "followToggle"));
        Point centre = vehicle(scene, id).centre();
        assertEquals(centre.x(), camera(scene).centre().x(), 1e-6);
        assertEquals(centre.y(), camera(scene).centre().y(), 1e-6);
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = {"T12", "ADVANCED", "SINGLE"})
    void aClickSelectsTheVehicleUnderThePointer(Kind kind) throws Exception {
        run(() -> {
            Scene scene = playing(kind);
            demo(scene).elapsed(10 * SECOND);
            demo(scene).pause();
            layout(scene);
            assertEquals(HINT, text(scene, "vehicleLabel"));
            Vehicle car = byDistance(scene, true);
            click(scene, car.centre());
            assertEquals(String.format(java.util.Locale.ROOT, "Car %d from %s, %.1f km/h", car.id(),
                    atlas.simulation.RoadNames.of(car.approach()), car.speed() * 3.6), text(scene, "vehicleLabel"));
            click(scene, new Point(-27, -27));
            assertEquals(HINT, text(scene, "vehicleLabel"), "nobody drives there");
            click(scene, car.centre());
            key(node(scene, "viewportHost"), KeyCode.ESCAPE, false);
            assertEquals(HINT, text(scene, "vehicleLabel"));
        });
    }

    @Test void followingReachesBeyondTheLimitsOfTheView() throws Exception {
        var chosen = new View(1.5, new Point(4, -3));
        Scene scene = on(() -> scene(1010, 490));
        int id = on(() -> {
            press(scene, "roadEditorToggle", "preset-" + RoadPreset.MAJOR_INTERSECTION, "applyRoadButton",
                    "runButton", "workspaceToggle");
            demo(scene).elapsed(10 * SECOND);
            demo(scene).pause();
            viewport(scene).setView(chosen);
            Vehicle far = byDistance(scene, false);
            assertTrue(Math.hypot(far.centre().x(), far.centre().y()) > 60);
            select(scene, far.id());
            press(scene, "followToggle");
            assertInTheMiddle(scene, far.id());
            assertEquals(chosen, viewport(scene).view(), "kept for later");
            for (int i = 0; i < 3; i++) {
                press(scene, "stepButton");
                assertInTheMiddle(scene, far.id());
            }
            return far.id();
        });
        Stage stage = on(Stage::new);
        try {
            double[] before = on(() -> {
                stage.setScene(scene);
                stage.show();
                layout(scene);
                double[] size = {scene.getWidth(), scene.getHeight(), viewport(scene).getWidth(),
                    viewport(scene).getHeight()};
                stage.setWidth(stage.getWidth() + 200);
                stage.setHeight(stage.getHeight() + 150);
                return size;
            });
            await("the resize", () -> scene.getWidth() > before[0] + 150 && scene.getHeight() > before[1] + 100);
            run(() -> {
                layout(scene);
                assertTrue(viewport(scene).getWidth() > before[2] && viewport(scene).getHeight() > before[3]);
                assertInTheMiddle(scene, id);
                press(scene, "followToggle");
                assertFalse(viewport(scene).isTracking());
                assertEquals(chosen, viewport(scene).view());
            });
        } finally {
            run(stage::close);
        }
    }

    @Test void movingTheViewEndsFollowing() throws Exception {
        run(() -> {
            Scene scene = t12At(10);
            press(scene, "followToggle"); // without a selection it takes the nearest
            int id = byDistance(scene, true).id();
            assertInTheMiddle(scene, id);
            double zoom = viewport(scene).camera().pixelsPerMetre();
            key(node(scene, "viewportHost"), KeyCode.PLUS, false);
            layout(scene);
            assertFalse(isOn(scene, "followToggle") || viewport(scene).isTracking());
            assertEquals(1.25 * zoom, viewport(scene).camera().pixelsPerMetre(), 1e-6, "goes on from there");
            assertTrue(text(scene, "vehicleLabel").contains(" " + id + " from "), "still selected");

            press(scene, "followToggle");
            key(node(scene, "viewportHost"), KeyCode.DIGIT0, false);
            assertFalse(isOn(scene, "followToggle"));
            assertEquals(View.FIT, viewport(scene).view());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"restartButton", "roadLayouts", "roadEditorToggle", "workspaceToggle", "escape", "gone"})
    void followingStopsWithWhatItFollows(String end) throws Exception {
        run(() -> {
            Scene scene = t12At(10);
            int id = playback(scene).vehicles().stream().filter(each -> each.approach() == Approach.NORTH)
                    .max(Comparator.comparingDouble(Vehicle::front)).orElseThrow().id(); // has had green so far
            select(scene, id);
            press(scene, "followToggle");
            assertInTheMiddle(scene, id);
            switch (end) {
                case "escape" -> key(node(scene, "followToggle"), KeyCode.ESCAPE, false);
                case "gone" -> {
                    demo(scene).togglePlay();
                    demo(scene).elapsed(100 * SECOND);
                }
                default -> press(scene, end);
            }
            assertFalse(viewport(scene).isTracking() || isOn(scene, "followToggle"));
            assertEquals(View.FIT, viewport(scene).view(), "the view from before");
            assertEquals(end.equals("gone") ? "Vehicle " + id + " is not on the road now" : HINT,
                    text(scene, "vehicleLabel"));
        });
    }

    @Test void aVehicleIsNoLongerCalledGoneAfterGoingBackToIt() throws Exception {
        Scene scene = on(() -> t12At(10));
        int id = on(() -> {
            int north = playback(scene).vehicles().stream().filter(each -> each.approach() == Approach.NORTH)
                    .max(Comparator.comparingDouble(Vehicle::front)).orElseThrow().id(); // has had green so far
            select(scene, north);
            press(scene, "followToggle");
            assertInTheMiddle(scene, north);
            demo(scene).togglePlay();
            demo(scene).elapsed(100 * SECOND);
            demo(scene).pause();
            assertTrue(playback(scene).vehicles().stream().noneMatch(each -> each.id() == north));
            String gone = "Vehicle " + north + " is not on the road now";
            assertEquals(gone, text(scene, "vehicleLabel"));
            press(scene, "gridToggle");
            assertEquals(gone, text(scene, "vehicleLabel"), "as long as the time is the same");
            demo(scene).seek(10 * SECOND);
            return north;
        });
        awaitReplay(scene);
        run(() -> {
            assertEquals(10 * SECOND, playback(scene).nanos());
            assertEquals(id, vehicle(scene, id).id(), "back on the road");
            assertEquals(HINT, text(scene, "vehicleLabel"));
            assertFalse(viewport(scene).isTracking() || isOn(scene, "followToggle"), "not selected again");
        });
    }

    @Test void theSelectionStaysWithTheVehicleWhenGoingBack() throws Exception {
        Scene scene = on(() -> t12At(12));
        int id = on(() -> {
            press(scene, "followToggle");
            return byDistance(scene, true).id();
        });
        run(() -> demo(scene).seek(11 * SECOND));
        awaitReplay(scene);
        run(() -> assertInTheMiddle(scene, id));
    }

    @Test void lookingChangesNothingInTheSimulation() throws Exception {
        run(() -> {
            Scene scene = t12At(10);
            press(scene, "gridToggle", "slowToggle", "boundsToggle", "nextVehicle", "previousVehicle",
                    "followToggle", "cleanToggle");
            assertEquals(10 * SECOND, playback(scene).nanos());
            demo(scene).togglePlay();
            for (int i = 0; i < 20; i++) {
                demo(scene).elapsed(SECOND);
                layout(scene);
            }
            DemoPlayback untouched = T12Demo.playback();
            untouched.play();
            untouched.advance(30 * SECOND);
            assertEquals(untouched.vehicles(), playback(scene).vehicles());
            assertEquals(untouched.signal(), playback(scene).signal());
        });
    }

    /** Focus needs a real window. */
    @Test void everyToolIsReachedWithTheKeyboard() throws Exception {
        run(() -> {
            Scene scene = scene(1010, 490);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            try {
                press(scene, "playButton", "stepButton");
                node(scene, "viewportHost").requestFocus();
                key(scene.getFocusOwner(), KeyCode.DIGIT3, true);
                layout(scene);
                assertTrue(onScreen(node(scene, "gridToggle")));
                node(scene, "gridToggle").requestFocus();
                for (String id : List.of("slowToggle", "boundsToggle", "cleanToggle",
                        "previousVehicle", "nextVehicle", "followToggle", "workspaceToggle", "historySlider",
                        "latestButton", "restartButton")) {
                    key(scene.getFocusOwner(), KeyCode.TAB, false);
                    assertEquals(id, scene.getFocusOwner().getId());
                }
                slider(scene).requestFocus();
                key(scene.getFocusOwner(), KeyCode.DIGIT3, true);
                layout(scene);
                assertEquals("workspaceToggle", scene.getFocusOwner().getId(), "the tools are gone");
                assertFalse(onScreen(slider(scene)));
                key(scene.getFocusOwner(), KeyCode.TAB, false);
                assertEquals("restartButton", scene.getFocusOwner().getId());
                key(scene.getFocusOwner(), KeyCode.DIGIT3, true);

                press(scene, "roadEditorToggle");
                key(node(scene, "viewportHost"), KeyCode.DIGIT3, true);
                press(scene, "roadEditorToggle");
                assertTrue(onScreen(node(scene, "gridToggle")), "the shortcut rests while a road is edited");
            } finally {
                stage.close();
            }
        });
    }

    // Layout

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1010,490"})
    void theToolsFitTheCardBesideAnyPanels(double width, double height) throws Exception {
        String size = (int) width + "x" + (int) height;
        Scene scene = on(() -> scene(width, height));
        run(() -> {
            press(scene, "roadEditorToggle", "preset-" + RoadPreset.MAJOR_INTERSECTION, "tab-VEHICLES",
                    "fleet-" + VehiclePreset.ALL_TYPES, "applyRoadButton", "runButton", "cycles-ADAPTIVE",
                    "playButton");
            demo(scene).elapsed(150 * SECOND);
            demo(scene).pause();
        });
        for (int state = 0; state < 4; state++) {
            boolean controls = state % 2 == 1;
            boolean analytics = state >= 2;
            String name = new String[] {"default", "controls", "analytics", "both"}[state] + "-" + size;
            run(() -> {
                panels(scene, controls, analytics);
                List<String> steady = List.of("playbackCard", "viewportHost", "statusSidebar", "cycleTrack",
                        "timeLabel", "workspaceToggle", "playButton", "cycleModes");
                List<Bounds> before = steady.stream().map(id -> bounds(scene, id)).toList();
                press(scene, "workspaceToggle", "gridToggle", "slowToggle", "nextVehicle");
                for (int i = 0; i < steady.size(); i++)
                    assertNear(before.get(i), bounds(scene, steady.get(i)), name + " " + steady.get(i));
                assertToolsFit(scene, name);
                save(scene, name);
                press(scene, "gridToggle", "slowToggle", "followToggle");
                save(scene, name + "-follow");
                press(scene, "followToggle", "workspaceToggle");
            });
        }
    }

    private static void assertNear(Bounds expected, Bounds actual, String what) {
        assertEquals(expected.getMinX(), actual.getMinX(), 0.5, what);
        assertEquals(expected.getMinY(), actual.getMinY(), 0.5, what);
        assertEquals(expected.getWidth(), actual.getWidth(), 0.5, what);
        assertEquals(expected.getHeight(), actual.getHeight(), 0.5, what);
    }

    private static void assertToolsFit(Scene scene, String name) {
        Bounds card = bounds(scene, "playbackCard");
        List<String> header = List.of("gridToggle", "slowToggle", "boundsToggle", "cleanToggle", "previousVehicle",
                "nextVehicle", "followToggle", "vehicleLabel", "workspaceToggle", "timeLabel");
        List<String> history = List.of("historySlider", "historyLabel", "latestButton");
        for (List<String> row : List.of(header, history))
            for (int i = 0; i < row.size(); i++) {
                Bounds box = bounds(scene, row.get(i));
                assertTrue(card.contains(box), name + " " + row.get(i));
                if (i > 0) assertTrue(bounds(scene, row.get(i - 1)).getMaxX() <= box.getMinX() + 0.5,
                        name + ": " + row.get(i - 1) + " covers " + row.get(i));
            }
        assertTrue(bounds(scene, "gridToggle").getMaxY() <= bounds(scene, "latestButton").getMinY() + 0.5, name);
        assertTrue(bounds(scene, "latestButton").getMaxY() <= bounds(scene, "playButton").getMinY() + 0.5, name);
        assertTrue(slider(scene).getWidth() > 300, name + " leaves " + slider(scene).getWidth());
        for (Node found : node(scene, "playbackCard").lookupAll("*"))
            if (found instanceof Labeled label && onScreen(label) && label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText(), name);
    }
}
