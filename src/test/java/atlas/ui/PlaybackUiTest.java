package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Point;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.SignalAspect;
import atlas.simulation.T12Demo;
import atlas.simulation.Vehicle;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.View;
import atlas.ui.viewport.ViewportPane;
import java.util.ArrayList;
import java.util.List;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Labeled;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The T12 demonstration in the whole dashboard. Scenes without a window have no running clock, so most
 * tests pass the time themselves.
 */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class PlaybackUiTest {
    private static final long SECOND = 1_000_000_000L;
    private static final List<String> OTHER_BUTTONS =
            List.of("restartButton", "stepButton", "nextPhaseButton", "speedButton");

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    private static TrafficDemo demo(Scene scene) {
        return controller(scene).demo();
    }

    private static State state(Scene scene) {
        return demo(scene).playback().state();
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static void press(Scene scene, String id) {
        fire(scene, id);
        layout(scene);
    }

    /** Opens the demonstration and pauses it at a time. */
    private static Scene pausedAt(double width, double height, double seconds) throws Exception {
        Scene scene = scene(width, height);
        fire(scene, "playButton");
        demo(scene).elapsed((long) (seconds * SECOND));
        fire(scene, "playButton");
        layout(scene);
        return scene;
    }

    private static void assertShows(Scene scene, String time, String phase, String remaining) {
        assertEquals(time + "  /  120.00 s", text(scene, "timeLabel"));
        assertEquals(phase, text(scene, "phaseStatusLabel"), "at " + time);
        assertEquals(remaining, text(scene, "countdownLabel"), "at " + time);
    }

    /** Only the drawing, looked up in metres. */
    private record Drawing(Image image, Camera camera) {
        static Drawing of(Scene scene) {
            ViewportPane viewport = controller(scene).viewport();
            var parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            return new Drawing(viewport.snapshot(parameters, null),
                    viewport.view().camera(viewport.getWidth(), viewport.getHeight()));
        }

        boolean shows(Point world) {
            double x = camera.screenX(world.x());
            double y = camera.screenY(world.y());
            return x > 20 && y > 20 && x < camera.width() - 20 && y < camera.height() - 20;
        }

        Color at(Point world) {
            return image.getPixelReader().getColor(
                    (int) camera.screenX(world.x()), (int) camera.screenY(world.y()));
        }
    }

    @Test void theDashboardStartsWithoutTheDemonstrationAndSaysHowToPlayIt() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            assertEquals("No scenario loaded", text(scene, "scenarioStatus"));
            assertEquals("No active phase", text(scene, "phaseStatusLabel"));
            assertEquals("—  /  — s", text(scene, "timeLabel"));
            assertEquals("Press Play to run the T12 traffic demo.", text(scene, "noteLabel"));
            assertFalse(node(scene, "playButton").isDisabled());
            for (String id : OTHER_BUTTONS) assertTrue(node(scene, id).isDisabled(), id);
            assertEquals(0, scene.getRoot().lookupAll(".phase-block").size());
        });
    }

    @Test void playOpensTheRealPlanAndEnablesTheControls() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            press(scene, "playButton");
            assertEquals(State.PLAYING, state(scene));
            assertEquals("T12 / Four-way junction", text(scene, "scenarioStatus"));
            assertEquals("Pause", text(scene, "playButton"));
            assertShows(scene, "0.00", "North green", "42.5 s");
            for (String id : OTHER_BUTTONS) assertFalse(node(scene, id).isDisabled(), id);

            List<String> cells = node(scene, "allocationTable").lookupAll(".table-cell-text").stream()
                    .map(cell -> ((Labeled) cell).getText()).toList();
            for (String expected : List.of("25", "10", "15", "8", "42.5", "17.0", "25.5", "15.0"))
                assertTrue(cells.contains(expected), expected + " in " + cells);
            assertEquals(4, cells.stream().filter("—"::equals).count(), "queues stay unknown");
            assertEquals("100.0 s", text(scene, "totalGreenLabel"));
            assertEquals("20.0 s", text(scene, "totalClearanceLabel"));
            assertEquals("120.0 s", text(scene, "cycleDurationLabel"));
            assertTrue(node(scene, "northQueue").isDisabled(), "editing stays off");
            assertTrue(node(scene, "applyButton").isDisabled(), "editing stays off");
        });
    }

    @Test void theTextsFollowTheCycleThroughYellowAndAllRed() throws Exception {
        run(() -> {
            Scene scene = pausedAt(1440, 900, 42);
            assertEquals("Play", text(scene, "playButton"));
            assertShows(scene, "42.00", "North green", "0.5 s");
            press(scene, "stepButton");
            assertShows(scene, "43.00", "North yellow", "2.5 s");
            for (int i = 0; i < 3; i++) press(scene, "stepButton");
            assertShows(scene, "46.00", "All red", "1.5 s");
            press(scene, "nextPhaseButton");
            assertShows(scene, "47.50", "East green", "17.0 s");
            assertEquals(State.PAUSED, state(scene));
        });
    }

    @Test void theCycleEndsAndCanBePlayedAgainOrRestarted() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            fire(scene, "playButton");
            demo(scene).elapsed(300 * SECOND);
            layout(scene);
            assertShows(scene, "120.00", "Cycle complete", "0.0 s");
            assertEquals("Play again", text(scene, "playButton"));
            assertLamps(scene, null, "at the end");
            press(scene, "playButton");
            assertEquals(State.PLAYING, state(scene));
            assertShows(scene, "0.00", "North green", "42.5 s");

            demo(scene).elapsed(10 * SECOND);
            press(scene, "restartButton");
            assertEquals(State.PAUSED, state(scene));
            assertShows(scene, "0.00", "North green", "42.5 s");
            assertEquals("Play", text(scene, "playButton"));
        });
    }

    @Test void theSpeedButtonShowsAndChangesTheSpeed() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            press(scene, "playButton");
            for (int speed : new int[] {1, 2, 4, 1}) {
                assertEquals("Speed   " + speed + "x", text(scene, "speedButton"));
                assertTrue(node(scene, "speedButton").getAccessibleText().contains(speed + "x"));
                double before = demo(scene).playback().seconds();
                demo(scene).elapsed(SECOND);
                assertEquals(before + speed, demo(scene).playback().seconds(), 1e-9);
                press(scene, "speedButton");
            }
        });
    }

    @Test void theTimelineIsToScaleWithAPlayhead() throws Exception {
        run(() -> {
            Scene scene = pausedAt(1440, 900, 60);
            Bounds track = bounds(scene, "cycleTrack");
            double perSecond = track.getWidth() / 120;
            List<Node> blocks = new ArrayList<>(scene.getRoot().lookupAll(".phase-block"));
            assertEquals(4, blocks.size());
            double[][] greens = {{0, 42.5}, {47.5, 64.5}, {69.5, 95}, {100, 115}};
            for (int i = 0; i < 4; i++) {
                Bounds block = blocks.get(i).localToScene(blocks.get(i).getLayoutBounds());
                assertEquals(track.getMinX() + greens[i][0] * perSecond, block.getMinX(), 1, "start " + i);
                assertEquals(track.getMinX() + greens[i][1] * perSecond, block.getMaxX(), 1, "end " + i);
                assertEquals(i == 1, blocks.get(i).getPseudoClassStates()
                        .contains(PseudoClass.getPseudoClass("active")), "active " + i);
            }
            Node playhead = scene.getRoot().lookup(".playhead");
            assertEquals(track.getMinX() + 60 * perSecond,
                    playhead.localToScene(playhead.getLayoutBounds()).getCenterX(), 0.5);
            assertEquals(12.5 / 17 * ((Region) node(scene, "phaseTrack")).getWidth(),
                    ((Region) node(scene, "phaseProgress")).getWidth(), 1, "progress of the green");
        });
    }

    /** At 1x and above, each approach shows one lit lamp of the right colour. */
    private static void assertLamps(Scene scene, Approach owner, String what) {
        Drawing drawing = Drawing.of(scene);
        SignalAspect ownerShows = demo(scene).playback().signal().aspect(
                owner == null ? Approach.NORTH : owner);
        double sidewalkOffset = T12Demo.GEOMETRY.inboundWidth() + 1.7;
        for (Approach approach : Approach.values()) {
            SignalAspect expected = approach == owner ? ownerShows : SignalAspect.RED;
            for (SignalAspect lamp : SignalAspect.values()) {
                Color color = drawing.at(approach.pointAt(15.6 + 1.05 * lamp.ordinal(), sidewalkOffset));
                String where = what + " " + approach + " " + lamp + ": " + color;
                assertEquals(lamp == expected, color.getBrightness() > 0.7, where);
                if (lamp != expected) continue;
                boolean red = color.getRed() > 0.7;
                boolean green = color.getGreen() > 0.6;
                assertEquals(lamp != SignalAspect.GREEN, red, where);
                assertEquals(lamp != SignalAspect.RED, green, where);
            }
        }
    }

    @Test void theLampsShowTheSignalsOfTheMoment() throws Exception {
        run(() -> {
            Scene scene = pausedAt(1440, 900, 1);
            assertLamps(scene, Approach.NORTH, "green");
            for (int i = 0; i < 42; i++) fire(scene, "stepButton");
            layout(scene);
            assertEquals(SignalAspect.YELLOW, demo(scene).playback().signal().aspect(Approach.NORTH));
            assertLamps(scene, Approach.NORTH, "yellow");
            for (int i = 0; i < 3; i++) fire(scene, "stepButton");
            layout(scene);
            assertLamps(scene, null, "all red");
            Approach[] others = {Approach.EAST, Approach.SOUTH, Approach.WEST};
            for (Approach approach : others) {
                press(scene, "nextPhaseButton");
                assertLamps(scene, approach, "next phase");
            }
        });
    }

    @Test void carsAreDrawnWhereTheSimulationHasThem() throws Exception {
        run(() -> {
            Scene scene = pausedAt(1440, 900, 46);
            for (View view : List.of(View.FIT, new View(2, new Point(12, 0)))) {
                controller(scene).viewport().setView(view);
                layout(scene);
                Drawing drawing = Drawing.of(scene);
                Color asphalt = drawing.at(new Point(0, 0));
                int seen = 0;
                for (Vehicle car : demo(scene).playback().vehicles()) {
                    if (!drawing.shows(car.centre())) continue;
                    seen++;
                    Color roof = drawing.at(car.centre());
                    assertTrue(roof.getBrightness() < asphalt.getBrightness() - 0.04, car + " is " + roof);
                }
                assertTrue(seen >= 3, "cars in view: " + seen);
            }
        });
    }

    @Test void theCameraAndThePanelsAreLeftAlone() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var chosen = new View(2.5, new Point(6, -4));
            controller(scene).viewport().setView(chosen);
            fire(scene, "controlsToggle");
            finishTransitions(scene);
            layout(scene);
            Bounds viewport = bounds(scene, "viewportHost");
            press(scene, "playButton");
            demo(scene).elapsed(5 * SECOND);
            layout(scene);
            assertEquals(chosen, controller(scene).viewport().view());
            assertEquals(viewport, bounds(scene, "viewportHost"));
            assertTrue(controller(scene).panels().controlsOpenProperty().get());

            fire(scene, "analyticsToggle");
            finishTransitions(scene);
            layout(scene);
            assertEquals(State.PLAYING, state(scene), "panels do not disturb playback");
            assertEquals(chosen, controller(scene).viewport().view());
        });
    }

    /** Paints with a counter in place of the traffic, which is swapped in on the first Play. */
    @Test void aPausedDemonstrationIsNotRedrawn() throws Exception {
        run(() -> {
            Scene scene = pausedAt(1440, 900, 5);
            int[] redraws = {0};
            controller(scene).viewport().setPainter((graphics, camera) -> redraws[0]++);
            layout(scene);
            assertEquals(1, redraws[0]);
            for (int i = 0; i < 5; i++) layout(scene);
            assertEquals(1, redraws[0], "nothing changed");
            press(scene, "stepButton");
            assertEquals(2, redraws[0], "one step, one redraw");
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1280,640", "1008,488"})
    void everyTextFitsAtEveryDensity(double width, double height) throws Exception {
        run(() -> {
            Scene scene = pausedAt(width, height, 100);
            assertNoTextIsCutOff(scene, "paused");
            assertEquals(4, scene.getRoot().lookupAll(".phase-name").stream()
                    .filter(Node::isVisible).count(), "phase names");
            press(scene, "playButton");
            assertNoTextIsCutOff(scene, "playing");
            demo(scene).elapsed(100 * SECOND);
            layout(scene);
            assertNoTextIsCutOff(scene, "complete");
        });
    }

    private static void assertNoTextIsCutOff(Scene scene, String what) {
        for (Node found : scene.getRoot().lookupAll("*"))
            if (found instanceof Labeled label && onScreen(label)
                    && label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText(), what);
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent())
            if (!at.isVisible()) return false;
        return true;
    }

    private static Stage window() throws Exception {
        return on(() -> {
            var stage = new Stage();
            stage.setScene(scene(1280, 700));
            stage.show();
            return stage;
        });
    }

    @Test void theClockRunsOnlyWhilePlayingInAVisibleWindow() throws Exception {
        Stage stage = window();
        try {
            Scene scene = on(stage::getScene);
            run(() -> {
                assertFalse(demo(scene).clockRunning(), "nothing runs at startup");
                fire(scene, "playButton");
                assertTrue(demo(scene).clockRunning());
            });
            await("time to pass", () -> demo(scene).playback().nanos() > 0);
            run(() -> {
                fire(scene, "playButton");
                assertFalse(demo(scene).clockRunning(), "paused");
                fire(scene, "playButton");
                assertTrue(demo(scene).clockRunning());
                fire(scene, "stepButton");
                assertFalse(demo(scene).clockRunning(), "stepping pauses");

                fire(scene, "playButton");
                demo(scene).elapsed(200 * SECOND);
                assertFalse(demo(scene).clockRunning(), "complete");

                fire(scene, "playButton");
                assertTrue(demo(scene).clockRunning(), "again");
                stage.hide();
                assertFalse(demo(scene).clockRunning(), "hidden");
                assertEquals(State.PAUSED, state(scene));
                stage.show();
                assertFalse(demo(scene).clockRunning(), "waits for Play");
            });
        } finally {
            run(stage::close);
        }
    }

    private static void key(Scene scene, KeyCode code) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(),
                    new KeyEvent(type, "", "", code, false, false, false, false));
        layout(scene);
    }

    @Test void theKeyboardReachesAndOperatesEveryPlaybackButton() throws Exception {
        Stage stage = window();
        try {
            run(() -> {
                Scene scene = stage.getScene();
                node(scene, "viewportHost").requestFocus();
                key(scene, KeyCode.TAB);
                assertEquals("playButton", scene.getFocusOwner().getId());
                key(scene, KeyCode.SPACE);
                assertEquals(State.PLAYING, state(scene));
                key(scene, KeyCode.SPACE);
                assertEquals(State.PAUSED, state(scene));
                assertEquals("playButton", scene.getFocusOwner().getId(), "keeps the focus");
                for (String id : List.of("stepButton", "nextPhaseButton", "speedButton",
                        "roadLayouts", "roadEditorToggle", "controlsToggle", "analyticsToggle",
                        "viewportHost", "restartButton")) {
                    key(scene, KeyCode.TAB);
                    assertEquals(id, scene.getFocusOwner().getId());
                }
            });
        } finally {
            run(stage::close);
        }
    }
}
