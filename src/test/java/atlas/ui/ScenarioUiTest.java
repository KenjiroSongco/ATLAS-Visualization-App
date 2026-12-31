package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import atlas.road.RoadPreset;
import atlas.simulation.AdvancedDemo;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.T12Demo;
import atlas.simulation.Vehicle;
import atlas.simulation.VehiclePreset;
import atlas.ui.RoadWorkspace.Mode;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.RoadPreviewPainter;
import atlas.ui.viewport.ViewportPane;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javafx.geometry.BoundingBox;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** An applied road that runs in the whole dashboard, and the ways to and from the demonstrations. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class ScenarioUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots", "scenario");
    private static final long SECOND = 1_000_000_000L;
    private static final String TITLE = "Applied road traffic";

    // Where SceneryPainter puts the lenses, from the stop line and from the curb.
    private static final double RED_LENS = 0.6;
    private static final double GREEN_LENS = 2.7;
    private static final double FIRST_SIGNAL = 1.7;
    private static final double SIGNAL_SPACING = 1.85;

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

    /** Applies a preset with mixed vehicles and runs it. */
    private static Scene running(double width, double height, RoadPreset road, VehiclePreset vehicles)
            throws Exception {
        Scene scene = scene(width, height);
        press(scene, "roadEditorToggle", "preset-" + road, "tab-VEHICLES", "fleet-" + vehicles,
                "applyRoadButton", "runButton");
        return scene;
    }

    private static TrafficDemo demo(Scene scene) {
        return controller(scene).demo();
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static int count(Scene scene, String id, String selector) {
        return node(scene, id).lookupAll(selector).size();
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent()) if (!at.isVisible()) return false;
        return true;
    }

    private static WritableImage picture(Scene scene) {
        var parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        return controller(scene).viewport().snapshot(parameters, null);
    }

    private static Camera camera(Scene scene) {
        ViewportPane viewport = controller(scene).viewport();
        return new RoadPreviewPainter(demo(scene).scenario().road(), null)
                .camera(viewport.view().camera(viewport.getWidth(), viewport.getHeight()));
    }

    private static Color at(WritableImage picture, Camera camera, Point world) {
        return picture.getPixelReader().getColor((int) camera.screenX(world.x()), (int) camera.screenY(world.y()));
    }

    private static void save(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++) copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name + ".png").toFile());
    }

    @Test void onlyTheAppliedRoadCanBeRun() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            press(scene, "roadEditorToggle");
            assertTrue(node(scene, "runButton").isDisabled(), "nothing is applied");
            press(scene, "applyRoadButton");
            assertFalse(node(scene, "runButton").isDisabled());
            press(scene, "preset-RESIDENTIAL");
            assertTrue(node(scene, "runButton").isDisabled(), "the changes are not applied");
            press(scene, "closeRoadButton");
            assertEquals(Mode.APPLIED, controller(scene).roads().mode());
            assertNull(demo(scene).scenario(), "closing does not run it");

            press(scene, "runButton");
            assertEquals(Mode.TRAFFIC, controller(scene).roads().mode());
            assertEquals(RoadPreset.STANDARD_URBAN.layout(), demo(scene).scenario().road());
            assertEquals(State.PLAYING, demo(scene).playback().state());
            assertEquals(TITLE, text(scene, "scenarioStatus"));
            assertEquals("Applied road  /  Playing", text(scene, "modeLabel"));
            assertTrue(onScreen(node(scene, "statusSidebar")));
            assertTrue(onScreen(node(scene, "playbackCard")));
        });
    }

    @ParameterizedTest
    @CsvSource({"RESIDENTIAL, CITY_STREETS", "STANDARD_URBAN, CITY_STREETS", "DEDICATED_TURNS, CITY_STREETS",
        "MAJOR_INTERSECTION, ALL_TYPES", "ASYMMETRIC, CITY_STREETS"})
    void vehiclesAreDrawnOnEveryPreset(RoadPreset road, VehiclePreset vehicles) throws Exception {
        run(() -> {
            Scene scene = running(1536, 793, road, vehicles);
            demo(scene).elapsed(6 * SECOND);
            layout(scene);
            save(scene, "running-" + road);
            WritableImage traffic = picture(scene);
            Camera camera = camera(scene);
            controller(scene).viewport().setPainter(new RoadPreviewPainter(demo(scene).scenario().road(), null));
            layout(scene);
            WritableImage empty = picture(scene);
            List<Vehicle> inView = demo(scene).playback().vehicles().stream()
                    .filter(vehicle -> Math.abs(vehicle.centre().x()) < 25 && Math.abs(vehicle.centre().y()) < 25)
                    .toList();
            assertFalse(inView.isEmpty());
            for (Vehicle vehicle : inView)
                assertNotEquals(at(empty, camera, vehicle.centre()), at(traffic, camera, vehicle.centre()),
                        vehicle::toString);
        });
    }

    @Test void theLampsShowWhatThePhaseReleases() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793, RoadPreset.STANDARD_URBAN, VehiclePreset.CARS_ONLY);
            demo(scene).elapsed(3 * SECOND);
            layout(scene);
            assertLamps(scene, true, false);
            press(scene, "nextPhaseButton");
            assertEquals("NS left green", text(scene, "phaseStatusLabel"));
            assertTrue(text(scene, "noteLabel").startsWith("NS left  /  Plan "), text(scene, "noteLabel"));
            assertLamps(scene, false, true);
        });
    }

    /** The round signal of the north arm, and the arrow behind it. */
    private static void assertLamps(Scene scene, boolean straight, boolean left) {
        var arm = new RoadGeometry(demo(scene).scenario().road()).arm(Approach.NORTH);
        WritableImage picture = picture(scene);
        Camera camera = camera(scene);
        for (int place = 0; place < 2; place++) {
            boolean green = place == 0 ? straight : left;
            double offset = arm.inboundWidth() + FIRST_SIGNAL + place * SIGNAL_SPACING;
            Color go = at(picture, camera, Approach.NORTH.pointAt(arm.stopLineDistance() + GREEN_LENS, offset));
            Color stop = at(picture, camera, Approach.NORTH.pointAt(arm.stopLineDistance() + RED_LENS, offset));
            assertEquals(green, go.getGreen() > 0.55 && go.getGreen() > go.getRed() + 0.2, place + " green " + go);
            assertEquals(!green, stop.getRed() > 0.55 && stop.getRed() > stop.getGreen() + 0.2,
                    place + " red " + stop);
        }
    }

    @Test void thePlaybackButtonsWorkAndARestartRepeatsTheTraffic() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793, RoadPreset.ASYMMETRIC, VehiclePreset.CITY_STREETS);
            press(scene, "playButton");
            assertEquals(State.PAUSED, demo(scene).playback().state());
            List<Vehicle> start = demo(scene).playback().vehicles();
            press(scene, "stepButton", "stepButton");
            assertEquals(2 * SECOND, demo(scene).playback().nanos());
            List<Vehicle> later = demo(scene).playback().vehicles();
            assertNotEquals(start, later);
            press(scene, "restartButton");
            assertEquals(start, demo(scene).playback().vehicles());
            press(scene, "speedButton", "playButton");
            demo(scene).elapsed(SECOND);
            assertEquals(later, demo(scene).playback().vehicles(), "one second at twice the speed");
            for (int i = 0; i < 4; i++) press(scene, "nextPhaseButton");
            assertEquals("Applied road  /  Complete", text(scene, "modeLabel"));
            assertTrue(text(scene, "noteLabel").startsWith("Cycle complete  /  Plan 120.00 of 120.00 s"),
                    text(scene, "noteLabel"));
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1010,490"})
    void sixPhasesAndABacklogFitAtEverySize(double width, double height) throws Exception {
        run(() -> {
            Scene scene = scene(width, height);
            press(scene, "roadEditorToggle", "scheme-CUSTOM", "phases-6");
            ((NumberBox) node(scene, "phase-EAST-LEFT")).setValue(4);
            ((NumberBox) node(scene, "phase-SOUTH-LEFT")).setValue(5);
            press(scene, "tab-DEMAND");
            for (Approach approach : Approach.values()) {
                press(scene, "demand-arm-" + approach);
                ((TextField) node(scene, "demand-QUEUE")).setText("60");
            }
            press(scene, "applyRoadButton", "runButton");
            demo(scene).elapsed(2 * SECOND);
            layout(scene);
            save(scene, "six-phases-" + (int) width + "x" + (int) height);
            assertEquals(6, count(scene, "cycleTrack", ".phase-block"));
            assertEquals(6 * 4, count(scene, "allocationTable", ".table-cell-text"));
            assertEquals("Eligible", text(scene, "referenceSpeedLabel"));
            assertTrue(text(scene, "noteLabel").endsWith(" waiting outside"), text(scene, "noteLabel"));

            var window = new BoundingBox(-0.5, -0.5, width + 1, height + 1);
            for (String id : List.of("topBar", "viewportHost", "statusSidebar", "playbackCard"))
                assertTrue(window.contains(bounds(scene, id)), id);
            assertTrue(bounds(scene, "allocationCard").contains(bounds(scene, "allocationTable")));
            for (Node found : scene.getRoot().lookupAll("*"))
                if (found instanceof Labeled label && onScreen(label) && label.getText() != null
                        && label.lookup(".text") instanceof Text shown)
                    assertEquals(label.getText(), shown.getText());
        });
    }

    @Test void theDemonstrationsComeBackAsTheyWere() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793, RoadPreset.MAJOR_INTERSECTION, VehiclePreset.ALL_TYPES);
            press(scene, "roadLayouts");
            assertEquals(AdvancedDemo.TITLE, text(scene, "scenarioStatus"));
            assertNull(demo(scene).scenario());
            assertEquals("Eligible cars", text(scene, "referenceSpeedLabel"));
            assertEquals(State.PAUSED, demo(scene).playback().state());

            press(scene, "roadEditorToggle", "runButton");
            assertEquals(TITLE, text(scene, "scenarioStatus"));
            assertFalse(((javafx.scene.control.ToggleButton) node(scene, "roadLayouts")).isSelected());

            press(scene, "roadEditorToggle");
            assertEquals(State.PAUSED, demo(scene).playback().state(), "not behind the editor");
            press(scene, "returnButton");
            assertEquals(T12Demo.TITLE, text(scene, "scenarioStatus"));
            assertEquals("T12 demo  /  Paused", text(scene, "modeLabel"));
            assertEquals("D03  /  Experimental", text(scene, "scoringTitleLabel"));
            assertEquals(4, count(scene, "cycleTrack", ".phase-block"));
            assertEquals(4 * 4, count(scene, "allocationTable", ".table-cell-text"));
            assertNotNull(controller(scene).roads().applied(), "kept for later");
        });
    }

    @Test void theSameRoadGoesOnWhereItWasPausedAndAChangedOneStartsAnew() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793, RoadPreset.STANDARD_URBAN, VehiclePreset.CARS_ONLY);
            demo(scene).elapsed(5 * SECOND);
            press(scene, "roadEditorToggle", "closeRoadButton", "runButton");
            assertEquals(5 * SECOND, demo(scene).playback().nanos());
            assertEquals(State.PLAYING, demo(scene).playback().state());

            press(scene, "roadEditorToggle", "tab-DEMAND");
            ((TextField) node(scene, "demand-SEED")).setText("77");
            press(scene, "applyRoadButton", "runButton");
            assertEquals(0, demo(scene).playback().nanos());
            assertEquals(77, demo(scene).scenario().demand().seed());
        });
    }

    /** Only a window that shows lets time pass by itself. */
    @Test void theClockPlaysTheAppliedRoadInAWindow() throws Exception {
        var stage = on(() -> {
            var window = new Stage();
            window.setScene(scene(1200, 650));
            window.show();
            press(window.getScene(), "roadEditorToggle", "applyRoadButton", "runButton");
            assertEquals("playButton", window.getScene().getFocusOwner().getId(), "the focus is not lost");
            return window;
        });
        try {
            await("the traffic to move", () -> demo(stage.getScene()).playback().nanos() > SECOND / 5);
        } finally {
            run(stage::close);
        }
    }
}
