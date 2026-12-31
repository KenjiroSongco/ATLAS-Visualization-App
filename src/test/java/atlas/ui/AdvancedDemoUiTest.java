package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Point;
import atlas.road.Turn;
import atlas.simulation.AdvancedDemo;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.SignalAspect;
import atlas.simulation.Vehicle;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.View;
import atlas.ui.viewport.ViewportPane;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Labeled;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The advanced demonstration in the whole dashboard, and the way there and back. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class AdvancedDemoUiTest {
    private static final long SECOND = 1_000_000_000L;

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    private static DemoPlayback playback(Scene scene) {
        return controller(scene).demo().playback();
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static void press(Scene scene, String id) {
        fire(scene, id);
        layout(scene);
    }

    private static Scene advanced(double width, double height) throws Exception {
        Scene scene = scene(width, height);
        press(scene, "roadLayouts");
        return scene;
    }

    private static void playUntilHeld(Scene scene) {
        fire(scene, "playButton");
        for (int i = 0; i < 800 && !playback(scene).holding(); i++) controller(scene).demo().elapsed(SECOND / 4);
        assertTrue(playback(scene).holding(), "a clearance is held");
        layout(scene);
    }

    private static Color colorAt(Scene scene, Point world) {
        ViewportPane viewport = controller(scene).viewport();
        var parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        Image image = viewport.snapshot(parameters, null);
        Camera camera = viewport.view().camera(viewport.getWidth(), viewport.getHeight());
        return image.getPixelReader().getColor(
                (int) camera.screenX(world.x()), (int) camera.screenY(world.y()));
    }

    @Test void theSwitchSaysWhatItDoesAndStartsOff() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var toggle = (ToggleButton) node(scene, "roadLayouts");
            assertFalse(toggle.isSelected());
            assertEquals("Advanced demo", toggle.getText());
            assertEquals("Advanced intersection demo", toggle.getAccessibleText());
            assertNotNull(toggle.getAccessibleHelp());
        });
    }

    @Test void theSwitchOpensTheDemonstrationPausedWithItsOwnPlan() throws Exception {
        run(() -> {
            Scene scene = advanced(1440, 900);
            assertEquals(State.PAUSED, playback(scene).state());
            assertEquals(AdvancedDemo.TITLE, text(scene, "scenarioStatus"));
            assertEquals("NS thru green", text(scene, "phaseStatusLabel"));
            assertEquals("0.00  /  120.00 s", text(scene, "timeLabel"));
            assertEquals("Straight and right, N and S  /  Plan 0.00 of 120.00 s  /  Overrun 0.00 s",
                    text(scene, "noteLabel"));
            assertEquals("Advanced demo  /  Paused", text(scene, "modeLabel"));
            assertEquals(4, scene.getRoot().lookupAll(".phase-block").size());
            List<String> cells = node(scene, "allocationTable").lookupAll(".table-cell-text").stream()
                    .map(cell -> ((Labeled) cell).getText()).toList();
            for (var group : AdvancedDemo.GROUPS) assertTrue(cells.contains(group.label()), cells.toString());
            assertFalse(cells.contains("—"), "the queues are known: " + cells);
            press(scene, "nextPhaseButton");
            assertEquals("NS left green", text(scene, "phaseStatusLabel"));
            assertTrue(text(scene, "noteLabel").startsWith("Protected left, N and S"));
        });
    }

    @Test void anOverrunIsShownApartFromThePlan() throws Exception {
        run(() -> {
            Scene scene = advanced(1440, 900);
            playUntilHeld(scene);
            controller(scene).demo().elapsed(SECOND / 2);
            layout(scene);
            assertTrue(playback(scene).holding());
            assertEquals("All red, clearing", text(scene, "phaseStatusLabel"));
            assertTrue(text(scene, "countdownLabel").startsWith("+"), text(scene, "countdownLabel"));
            assertEquals("over plan", text(scene, "countdownUnitLabel"));

            press(scene, "nextPhaseButton");
            double overrun = playback(scene).overrunSeconds();
            assertTrue(overrun > 1);
            assertEquals("remaining", text(scene, "countdownUnitLabel"));
            assertTrue(text(scene, "timeLabel").endsWith(
                    String.format(java.util.Locale.ROOT, "%.2f s", 120 + overrun)), text(scene, "timeLabel"));
            assertTrue(text(scene, "noteLabel").contains("of 120.00 s"), text(scene, "noteLabel"));
            assertTrue(text(scene, "cycleDurationLabel").startsWith("120.0 + "));
            assertEquals("20.0 s", text(scene, "totalClearanceLabel"), "as planned");

            Node playhead = scene.getRoot().lookup(".playhead");
            var track = bounds(scene, "cycleTrack");
            assertEquals(track.getMinX() + playback(scene).planSeconds() / 120 * track.getWidth(),
                    playhead.localToScene(playhead.getLayoutBounds()).getCenterX(), 0.5, "follows the plan");
        });
    }

    @Test void bothTimesAreTheSameOnceComplete() throws Exception {
        run(() -> {
            Scene scene = advanced(1440, 900);
            for (int i = 0; i < 20 && playback(scene).state() != State.COMPLETE; i++) {
                assertTrue(text(scene, "timeLabel").startsWith(
                        PlaybackBarController.time(playback(scene).nanos()) + "  /  "), "rounded down until the end");
                press(scene, "nextPhaseButton");
            }
            assertEquals(State.COMPLETE, playback(scene).state());
            String total = String.format(java.util.Locale.ROOT, "%.2f",
                    playback(scene).plan().cycleSeconds() + playback(scene).overrunSeconds());
            assertEquals(total + "  /  " + total + " s", text(scene, "timeLabel"));
        });
    }

    @Test void switchingBackGivesTheUnchangedT12DemoAndKeepsTheViewAndSpeed() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var chosen = new View(2, new Point(5, -5));
            controller(scene).viewport().setView(chosen);
            press(scene, "roadLayouts");
            press(scene, "speedButton");
            press(scene, "playButton");
            controller(scene).demo().elapsed(5 * SECOND);
            press(scene, "roadLayouts");
            assertEquals(State.PAUSED, playback(scene).state());
            assertEquals(2, playback(scene).speed());
            assertEquals(chosen, controller(scene).viewport().view());
            assertEquals("T12 / Four-way junction", text(scene, "scenarioStatus"));
            assertEquals("North green", text(scene, "phaseStatusLabel"));
            assertEquals("42.5 s", text(scene, "countdownLabel"));
            assertEquals("0.00  /  120.00 s", text(scene, "timeLabel"));
            assertEquals("Demo traffic is simulated, not measured.", text(scene, "noteLabel"));
            assertEquals(4, node(scene, "allocationTable").lookupAll(".table-cell-text").stream()
                    .filter(cell -> ((Labeled) cell).getText().equals("—")).count(), "queues are unknown again");
        });
    }

    private static void assertScoringCard(Scene scene, String title, String firstName, String first,
            String secondName, String second) {
        assertEquals(title, text(scene, "scoringTitleLabel"));
        assertEquals(firstName, text(scene, "referenceSpeedNameLabel"));
        assertEquals(first, text(scene, "referenceSpeedLabel"));
        assertEquals(secondName, text(scene, "sensitivityNameLabel"));
        assertEquals(second, text(scene, "sensitivityLabel"));
    }

    private static void assertQueueOnly(Scene scene) {
        assertScoringCard(scene, "Queue-only demand",
                "Initial queue", "Eligible cars", "Measured speed", "Not used");
    }

    private static void assertD03(Scene scene) {
        assertScoringCard(scene, "D03  /  Experimental",
                "Reference speed", "40 km/h", "Sensitivity (alpha)", "0.50");
    }

    @Test void theScoringCardShowsD03OnlyWhereItIsUsed() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            assertD03(scene);
            press(scene, "roadLayouts");
            assertQueueOnly(scene);
            press(scene, "nextPhaseButton");
            assertQueueOnly(scene);
            assertTrue(node(scene, "scoringCard").isVisible());

            fire(scene, "analyticsToggle");
            finishTransitions(scene);
            assertFalse(node(scene, "scoringCard").isVisible(), "Analytics Studio replaces the card");
            press(scene, "roadLayouts");
            assertFalse(node(scene, "scoringCard").isVisible(), "changing the demonstration does not show it");
            assertTrue(node(scene, "cycleSummaryCard").isVisible());
            fire(scene, "analyticsToggle");
            finishTransitions(scene);
            assertTrue(node(scene, "scoringCard").isVisible());
            assertD03(scene);
        });
    }

    @Test void carsArrowsAndTurnSignalsAreDrawn() throws Exception {
        run(() -> {
            Scene scene = advanced(1440, 900);
            Color asphalt = colorAt(scene, new Point(0, 0));
            int seen = 0;
            for (Vehicle car : playback(scene).vehicles()) {
                if (Math.abs(car.centre().x()) > 45 || Math.abs(car.centre().y()) > 27) continue;
                seen++;
                assertTrue(colorAt(scene, car.centre()).getBrightness() < asphalt.getBrightness() - 0.04,
                        car.toString());
            }
            assertTrue(seen >= 8, "cars in view: " + seen);
            // The far arrows, which the short queues from east and west leave free.
            for (Approach approach : List.of(Approach.EAST, Approach.WEST))
                for (double offset : new double[] {1.75, 5.25})
                    assertTrue(colorAt(scene, approach.pointAt(42.5, offset)).getBrightness() > 0.85,
                            approach + " arrow at " + offset);

            press(scene, "nextPhaseButton");
            assertEquals(SignalAspect.GREEN, playback(scene).signal().aspect(Approach.NORTH, Turn.LEFT));
            for (Approach approach : Approach.values()) {
                boolean served = approach == Approach.NORTH || approach == Approach.SOUTH;
                // Green lamps of the signal for left turns and of the one for everybody else.
                Color left = colorAt(scene, approach.pointAt(17.7, 10.55));
                Color straight = colorAt(scene, approach.pointAt(17.7, 8.7));
                assertEquals(served, left.getBrightness() > 0.7, approach + " left " + left);
                assertTrue(straight.getBrightness() < 0.5, approach + " straight " + straight);
            }
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1280,640", "1008,488"})
    void everyTextFitsAtEveryDensity(double width, double height) throws Exception {
        run(() -> {
            Scene scene = advanced(width, height);
            assertNoTextIsCutOff(scene, "at the start");
            playUntilHeld(scene);
            assertNoTextIsCutOff(scene, "held");
            fire(scene, "analyticsToggle");
            finishTransitions(scene);
            controller(scene).demo().elapsed(300 * SECOND);
            layout(scene);
            assertEquals(State.COMPLETE, playback(scene).state());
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

    @Test void switchingWhilePlayingStopsTheClockUntilPlay() throws Exception {
        Stage stage = on(() -> {
            var window = new Stage();
            window.setScene(scene(1280, 700));
            window.show();
            return window;
        });
        try {
            run(() -> {
                Scene scene = stage.getScene();
                fire(scene, "playButton");
                assertTrue(controller(scene).demo().clockRunning());
                fire(scene, "roadLayouts");
                assertFalse(controller(scene).demo().clockRunning());
                fire(scene, "playButton");
                assertTrue(controller(scene).demo().clockRunning());
            });
            await("time to pass", () -> playback(stage.getScene()).nanos() > 0);
        } finally {
            run(stage::close);
        }
    }
}
