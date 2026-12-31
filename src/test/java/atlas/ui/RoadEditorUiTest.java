package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.LaneUse;
import atlas.road.Point;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.AdvancedDemo;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.PhaseScheme;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.T12Demo;
import atlas.simulation.VehicleMix;
import atlas.simulation.VehiclePreset;
import atlas.simulation.VehicleType;
import atlas.ui.RoadEditorModel.Tab;
import atlas.ui.RoadWorkspace.Mode;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.RoadPreviewPainter;
import atlas.ui.viewport.View;
import atlas.ui.viewport.ViewportPane;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The road editor in the whole dashboard: editing, the preview, applying, and the way back to the traffic. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class RoadEditorUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots", "road-editor");
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    private static final String PREVIEW_TITLE = "Road layout preview";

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

    private static Scene editing(double width, double height) throws Exception {
        Scene scene = scene(width, height);
        press(scene, "roadEditorToggle");
        return scene;
    }

    private static void choose(Scene scene, String id, int index) {
        ((NumberBox) node(scene, id)).setValue(index);
        layout(scene);
    }

    private static void type(Scene scene, String id, String text) {
        ((TextField) node(scene, id)).setText(text);
        layout(scene);
    }

    private static RoadWorkspace roads(Scene scene) {
        return controller(scene).roads();
    }

    private static RoadEditorModel model(Scene scene) {
        return roads(scene).model();
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static boolean selected(Scene scene, String id) {
        return ((ToggleButton) node(scene, id)).isSelected();
    }

    private static List<String> problems(Scene scene) {
        return ((Parent) node(scene, "problemList")).getChildrenUnmodifiable().stream()
                .map(problem -> ((Labeled) problem).getText()).toList();
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent())
            if (!at.isVisible()) return false;
        return true;
    }

    private static void assertMode(Scene scene, Mode mode) {
        assertEquals(mode, roads(scene).mode());
        boolean traffic = mode == Mode.TRAFFIC;
        assertEquals(mode == Mode.EDITING, onScreen(node(scene, "roadDrawer")), "editor");
        assertEquals(!traffic, onScreen(node(scene, "roadSummary")), "road summary");
        assertEquals(traffic, onScreen(node(scene, "statusSidebar")), "traffic status");
        assertEquals(traffic, onScreen(node(scene, "playbackCard")), "playback");
        assertEquals(mode == Mode.EDITING, selected(scene, "roadEditorToggle"), "button");
        if (traffic) assertNotEquals(PREVIEW_TITLE, text(scene, "scenarioStatus"));
        else assertEquals(PREVIEW_TITLE, text(scene, "scenarioStatus"));
    }

    /** The drawing at a position of the road that is being edited, in metres. */
    private static Color previewAt(Scene scene, Point world) {
        ViewportPane viewport = controller(scene).viewport();
        var parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        Camera camera = new RoadPreviewPainter(model(scene).draft().road(), null)
                .camera(viewport.view().camera(viewport.getWidth(), viewport.getHeight()));
        return viewport.snapshot(parameters, null).getPixelReader().getColor(
                (int) camera.screenX(world.x()), (int) camera.screenY(world.y()));
    }

    private static void assertAsphalt(Scene scene, Point world, String what) {
        Color color = previewAt(scene, world);
        assertTrue(color.getBrightness() < 0.45, what + " is " + color);
    }

    private static void assertGrass(Scene scene, Point world, String what) {
        Color color = previewAt(scene, world);
        assertTrue(color.getGreen() > color.getRed() + 0.02 && color.getBrightness() > 0.6, what + " is " + color);
    }

    private static void save(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++)
                copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name + ".png").toFile());
    }

    /** Everything is in the window, nothing overlaps, no text is cut off and the preview has its space. */
    private static void assertFits(Scene scene, String state) throws Exception {
        String where = (int) scene.getWidth() + "x" + (int) scene.getHeight() + "-" + state;
        save(scene, where);
        var window = new BoundingBox(-0.5, -0.5, scene.getWidth() + 1, scene.getHeight() + 1);
        List<String> regions = Stream.of("topBar", "roadDrawer", "viewportHost", "roadSummary")
                .filter(id -> onScreen(node(scene, id))).toList();
        for (String id : regions) assertTrue(window.contains(bounds(scene, id)), where + " " + id);
        for (int i = 0; i < regions.size(); i++)
            for (int j = i + 1; j < regions.size(); j++) {
                Bounds a = bounds(scene, regions.get(i));
                Bounds b = bounds(scene, regions.get(j));
                assertTrue(a.getMaxX() <= b.getMinX() + 0.5 || b.getMaxX() <= a.getMinX() + 0.5
                        || a.getMaxY() <= b.getMinY() + 0.5 || b.getMaxY() <= a.getMinY() + 0.5,
                        where + ": " + regions.get(i) + " overlaps " + regions.get(j));
            }
        Bounds viewport = bounds(scene, "viewportHost");
        assertTrue(viewport.getWidth() >= 320 && viewport.getHeight() >= 180, where + " preview: " + viewport);
        for (Node found : scene.getRoot().lookupAll("*"))
            if (found instanceof Labeled label && onScreen(label) && label.getText() != null
                    && label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText(), where);
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1280,640", "1010,490", "1008,488"})
    void theEditorFitsBesideThePreviewAtEverySize(double width, double height) throws Exception {
        run(() -> {
            Scene scene = editing(width, height);
            assertFits(scene, "standard");
            press(scene, "preset-MAJOR_INTERSECTION", "scheme-CUSTOM", "phases-6");
            type(scene, "laneWidthField", "wide");
            assertFalse(problems(scene).isEmpty());
            assertFits(scene, "problems");
            for (String id : List.of("closeRoadButton", "applyRoadButton", "undoRoadButton", "editorStatus"))
                assertTrue(bounds(scene, "roadDrawer").contains(bounds(scene, id)), id + " never scrolls away");
            assertTrue(bounds(scene, "roadSummary").contains(bounds(scene, "returnButton")));

            press(scene, "preset-ASYMMETRIC", "scheme-SEQUENTIAL", "applyRoadButton", "closeRoadButton");
            assertMode(scene, Mode.APPLIED);
            assertFits(scene, "applied");
        });
    }

    @Test void theButtonOpensAndClosesTheEditor() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            Bounds before = bounds(scene, "viewportHost");
            assertNull(scene.lookup("#roadDrawer"), "loaded when it is first needed");
            press(scene, "roadEditorToggle");
            assertMode(scene, Mode.EDITING);
            press(scene, "roadEditorToggle");
            assertMode(scene, Mode.TRAFFIC);
            assertEquals(before, bounds(scene, "viewportHost"));
            assertEquals("No scenario loaded", text(scene, "scenarioStatus"));
            press(scene, "roadEditorToggle", "closeRoadButton");
            assertMode(scene, Mode.TRAFFIC);
            assertEquals(1, scene.getRoot().lookupAll("#roadEditor").size(), "loaded once");
        });
    }

    @Test void editingOneArmShowsInThePreviewAndLeavesTheOthers() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            Point newLane = Approach.NORTH.pointAt(18, 12.25);
            Point opposite = Approach.SOUTH.pointAt(18, 12.25);
            assertGrass(scene, newLane, "before");
            press(scene, "arm-NORTH", "inbound-4");
            assertAsphalt(scene, newLane, "the fourth lane");
            assertGrass(scene, opposite, "the south arm");

            press(scene, "arm-EAST", "outbound-3");
            var road = model(scene).draft().road();
            assertEquals(4, road.arm(Approach.NORTH).inboundLanes());
            assertEquals(2, road.arm(Approach.NORTH).outboundLanes());
            assertEquals(2, road.arm(Approach.EAST).inboundLanes());
            assertEquals(3, road.arm(Approach.EAST).outboundLanes());
            for (Approach other : List.of(Approach.SOUTH, Approach.WEST))
                assertEquals(RoadPreset.STANDARD_URBAN.layout().arm(other), road.arm(other));
            assertEquals("Custom road", text(scene, "roadName"));
            for (RoadPreset preset : RoadPreset.values()) assertFalse(selected(scene, "preset-" + preset));

            press(scene, "arm-NORTH");
            assertTrue(selected(scene, "inbound-4"), "each arm shows its own lanes");
            assertTrue(selected(scene, "outbound-2"));
            assertEquals("Turns from the North arm", text(scene, "lanesHeading"));
        });
    }

    @Test void theTurnsAndTargetLanesOfALaneCanBeChosen() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "arm-SOUTH", "inbound-3");
            assertTrue(node(scene, "target-1-LEFT").isDisabled(), "nowhere to go while it is prohibited");
            press(scene, "permit-1-LEFT");
            assertFalse(node(scene, "target-1-LEFT").isDisabled());
            choose(scene, "target-1-LEFT", 1);
            assertEquals(LaneUse.CLOSED.with(Turn.LEFT, 1).with(Turn.STRAIGHT, 1),
                    model(scene).draft().road().arm(Approach.SOUTH).inbound().get(1));
            press(scene, "permit-1-STRAIGHT");
            assertEquals(LaneUse.CLOSED.with(Turn.LEFT, 1),
                    model(scene).draft().road().arm(Approach.SOUTH).inbound().get(1));
            press(scene, "usualTurnsButton");
            assertFalse(((CheckBox) node(scene, "permit-1-LEFT")).isSelected());
            assertTrue(((CheckBox) node(scene, "permit-1-STRAIGHT")).isSelected());
        });
    }

    @Test void aBrokenRoadIsExplainedAndCanBeRepairedStepByStep() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "arm-WEST", "outbound-1");
            assertEquals(2, problems(scene).size());
            assertTrue(problems(scene).getFirst().startsWith("North lane 2 turning right leads to West outbound lane 2"));
            assertEquals("2 things to fix, listed on the right", text(scene, "editorStatus"));
            assertTrue(node(scene, "applyRoadButton").isDisabled());
            press(scene, "applyRoadButton");
            assertNull(roads(scene).applied());

            press(scene, "arm-NORTH");
            Node target = node(scene, "target-1-RIGHT");
            assertTrue(target.getPseudoClassStates().contains(INVALID), "marked where it is wrong");
            choose(scene, "target-1-RIGHT", 0);
            assertFalse(target.getPseudoClassStates().contains(INVALID));
            assertEquals(1, problems(scene).size());
            press(scene, "arm-EAST", "usualTurnsButton");
            assertEquals(List.of(), problems(scene));
            assertFalse(onScreen(node(scene, "problemList")));
            assertEquals("Ready to apply", text(scene, "checkStatus"));
            press(scene, "applyRoadButton");
            assertEquals(1, roads(scene).applied().road().arm(Approach.WEST).outboundLanes());
            assertEquals("Applied", text(scene, "editorStatus"));
        });
    }

    @Test void measurementsAreCheckedWhileTheyAreTyped() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            type(scene, "laneWidthField", "4.");
            assertEquals("4.", ((TextField) node(scene, "laneWidthField")).getText(), "typing is not interrupted");
            assertEquals(4, model(scene).draft().road().laneWidth());
            assertEquals("4 m", text(scene, "laneWidthValue"));

            type(scene, "laneWidthField", "40");
            assertTrue(onScreen(node(scene, "laneWidthAdvice")));
            assertEquals("Lane width must be a number from 2.75 to 4.5 m.", text(scene, "laneWidthAdvice"));
            assertTrue(node(scene, "laneWidthField").getPseudoClassStates().contains(INVALID));
            assertTrue(node(scene, "applyRoadButton").isDisabled());
            assertEquals(4, model(scene).draft().road().laneWidth());

            type(scene, "cornerRadiusField", "10");
            assertEquals(10, model(scene).draft().road().cornerRadius());
            press(scene, "preset-RESIDENTIAL");
            assertEquals("3.5", ((TextField) node(scene, "laneWidthField")).getText());
            assertFalse(onScreen(node(scene, "laneWidthAdvice")));
            assertFalse(node(scene, "applyRoadButton").isDisabled());
        });
    }

    @Test void phasesFollowTheSchemeAndCustomOnesRejectConflicts() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            assertFalse(onScreen(node(scene, "customPhases")));
            press(scene, "scheme-SEQUENTIAL");
            assertEquals(4, node(scene, "phaseList").lookupAll(".phase-entry").size());
            assertEquals("120 s cycle: 100 s green, 20 s clearance", text(scene, "timingNote"));

            press(scene, "scheme-PROTECTED_LEFTS", "scheme-CUSTOM");
            assertTrue(onScreen(node(scene, "customPhases")));
            assertTrue(selected(scene, "phases-4"));
            assertEquals(1, ((NumberBox) node(scene, "phase-NORTH-LEFT")).getValue(), "as before the change");
            choose(scene, "phase-NORTH-LEFT", 0);
            assertEquals(1, problems(scene).size());
            assertTrue(problems(scene).getFirst().startsWith("Phase 1 releases North left and South straight"));
            assertTrue(node(scene, "applyRoadButton").isDisabled());
            choose(scene, "phase-NORTH-LEFT", 1);

            press(scene, "phases-5");
            assertEquals(List.of("Phase 5 has no movement. Give it one or use fewer phases."), problems(scene));
            choose(scene, "phase-EAST-LEFT", 4);
            press(scene, "applyRoadButton");
            assertEquals(5, roads(scene).applied().phases().size());

            press(scene, "phases-4");
            assertNull(((NumberBox) node(scene, "phase-EAST-LEFT")).getValue(), "its phase is gone");
            assertTrue(node(scene, "phase-EAST-LEFT").getPseudoClassStates().contains(INVALID));
            assertEquals(5, roads(scene).applied().phases().size(), "still the applied ones");
        });
    }

    @Test void theAppliedRoadStaysOnScreenAndEverythingIsKeptOnReopening() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "arm-NORTH", "inbound-4", "applyRoadButton");
            var applied = roads(scene).applied();
            press(scene, "scheme-SEQUENTIAL", "arm-WEST", "outbound-1");
            ScenarioDraft draft = model(scene).draft();
            press(scene, "closeRoadButton");
            assertMode(scene, Mode.APPLIED);
            assertSame(applied, roads(scene).applied(), "the broken draft changed nothing");
            assertEquals("Applied road", text(scene, "checkStatus"));
            assertEquals(List.of(), problems(scene));

            press(scene, "roadEditorToggle");
            assertEquals(draft, model(scene).draft());
            assertTrue(selected(scene, "arm-WEST"));
            assertTrue(selected(scene, "outbound-1"));
            assertTrue(selected(scene, "scheme-SEQUENTIAL"));
            assertFalse(problems(scene).isEmpty());

            press(scene, "returnButton");
            assertMode(scene, Mode.TRAFFIC);
            press(scene, "roadEditorToggle");
            assertEquals(draft, model(scene).draft(), "leaving for the traffic keeps it too");
            press(scene, "undoRoadButton");
            assertEquals(applied.road(), model(scene).draft().road());
            assertEquals(PhaseScheme.PROTECTED_LEFTS, model(scene).draft().scheme());
            assertAsphalt(scene, Approach.NORTH.pointAt(18, 12.25), "the applied fourth lane");
        });
    }

    @Test void noDemonstrationPlaysBehindThePreview() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            press(scene, "playButton");
            controller(scene).demo().elapsed(5_000_000_000L);
            press(scene, "roadEditorToggle");
            var playback = controller(scene).demo().playback();
            assertEquals(State.PAUSED, playback.state());
            long paused = playback.nanos();
            for (String id : List.of("playButton", "stepButton", "nextPhaseButton", "restartButton"))
                press(scene, id);
            assertEquals(State.PAUSED, playback.state());
            press(scene, "applyRoadButton", "closeRoadButton", "playButton");
            assertMode(scene, Mode.APPLIED);
            assertEquals(State.PAUSED, playback.state());
            assertEquals(paused, playback.nanos());

            press(scene, "returnButton");
            assertMode(scene, Mode.TRAFFIC);
            assertEquals(T12Demo.TITLE, text(scene, "scenarioStatus"));
            assertEquals(paused, controller(scene).demo().playback().nanos(), "where it was paused");
            press(scene, "playButton");
            assertEquals(State.PLAYING, controller(scene).demo().playback().state());
        });
    }

    @Test void returningAlwaysLeadsToT12() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            assertEquals("Return to T12 demo", text(scene, "returnButton"));
            press(scene, "returnButton");
            assertMode(scene, Mode.TRAFFIC);
            assertEquals(T12Demo.TITLE, text(scene, "scenarioStatus"), "even if it was never played");

            press(scene, "roadLayouts", "roadEditorToggle", "applyRoadButton", "closeRoadButton");
            assertMode(scene, Mode.APPLIED);
            press(scene, "returnButton");
            assertMode(scene, Mode.TRAFFIC);
            assertFalse(selected(scene, "roadLayouts"));
            assertEquals(T12Demo.TITLE, text(scene, "scenarioStatus"));
            assertNotNull(roads(scene).applied(), "kept for later");
        });
    }

    @Test void theAdvancedSwitchLeavesTheEditorForItsDemonstration() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "roadLayouts");
            assertMode(scene, Mode.TRAFFIC);
            assertEquals(AdvancedDemo.TITLE, text(scene, "scenarioStatus"));
            assertEquals(State.PAUSED, controller(scene).demo().playback().state());
        });
    }

    @Test void theEditorAndThePanelsTakeTurns() throws Exception {
        run(() -> {
            Scene scene = scene(1010, 490);
            press(scene, "controlsToggle", "analyticsToggle", "roadEditorToggle");
            assertMode(scene, Mode.EDITING);
            assertFalse(controller(scene).panels().controlsOpenProperty().get());
            assertFalse(controller(scene).panels().analyticsOpenProperty().get());
            for (String panel : List.of("controlsToggle", "analyticsToggle")) {
                press(scene, panel);
                assertMode(scene, Mode.TRAFFIC);
                assertTrue(selected(scene, panel));
                press(scene, "roadEditorToggle");
                assertFalse(selected(scene, panel));
            }
        });
    }

    @Test void thePreviewKeepsTheViewThatWasChosen() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            var chosen = new View(2, new Point(5, -5));
            controller(scene).viewport().setView(chosen);
            press(scene, "preset-MAJOR_INTERSECTION", "arm-EAST", "applyRoadButton", "closeRoadButton");
            assertEquals(chosen, controller(scene).viewport().view());
        });
    }

    @Test void everyInputHasAName() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "scheme-CUSTOM", "tab-VEHICLES");
            Node editor = node(scene, "roadEditor");
            int inputs = 0;
            for (String selector : List.of(".choice", ".check-box", ".number-box", ".dimension-field"))
                for (Node input : editor.lookupAll(selector)) {
                    inputs++;
                    assertNotNull(input.getAccessibleText(), selector + " " + input.getId());
                    assertFalse(input.getAccessibleText().isBlank(), selector + " " + input.getId());
                }
            // 5 presets, 4 arms, 2 x 4 counts, 4 schemes and 5 numbers of phases; 6 turns; 6 + 12 lists; 2 fields.
            int road = 26 + 6 + 18 + 2;
            int vehicles = VehiclePreset.values().length + VehicleType.values().length;
            int demand = Approach.values().length + DemandField.values().length;
            assertEquals(Tab.values().length + road + vehicles + demand, inputs);
            assertSame(node(scene, "laneWidthField"), ((javafx.scene.control.Label)
                    node(scene, "laneWidthName")).getLabelFor());
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1280,640", "1010,490", "1008,488"})
    void theVehiclesFitInTheSameSpaceAtEverySize(double width, double height) throws Exception {
        run(() -> {
            Scene scene = editing(width, height);
            Bounds preview = bounds(scene, "viewportHost");
            press(scene, "tab-VEHICLES");
            assertEquals(preview, bounds(scene, "viewportHost"), "the preview keeps its space");
            assertFits(scene, "vehicles");
            press(scene, "fleet-ALL_TYPES");
            type(scene, "share-BUS", "-5");
            assertFalse(problems(scene).isEmpty());
            assertFits(scene, "vehicle-problems");
            for (String id : List.of("closeRoadButton", "tab-ROAD", "tab-VEHICLES", "applyRoadButton",
                    "undoRoadButton", "editorStatus"))
                assertTrue(bounds(scene, "roadDrawer").contains(bounds(scene, id)), id + " never scrolls away");
            press(scene, "tab-ROAD", "preset-MAJOR_INTERSECTION", "tab-VEHICLES", "fleet-ALL_TYPES",
                    "applyRoadButton", "closeRoadButton");
            assertMode(scene, Mode.APPLIED);
            assertFits(scene, "vehicles-applied");
        });
    }

    @Test void vehiclesThatDoNotFitAreExplainedUntilTheRoadSuitsThem() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "tab-VEHICLES");
            assertFalse(onScreen(node(scene, "roadEditorScroll")));
            assertTrue(onScreen(node(scene, "vehicleEditorScroll")));
            assertTrue(selected(scene, "fleet-CARS_ONLY"));
            press(scene, "fleet-ALL_TYPES");
            assertEquals("5", ((TextField) node(scene, "share-BUS")).getText());
            assertEquals(1, problems(scene).size());
            assertTrue(problems(scene).getFirst().contains("Use a corner radius of 7.5 m or a lane width of 4 m"));
            assertTrue(node(scene, "applyRoadButton").isDisabled());

            press(scene, "tab-ROAD");
            assertTrue(onScreen(node(scene, "roadEditorScroll")));
            type(scene, "cornerRadiusField", "7.5");
            assertEquals(List.of(), problems(scene));
            press(scene, "applyRoadButton");
            assertEquals(VehiclePreset.ALL_TYPES.mix(), roads(scene).applied().vehicles());
            assertEquals(VehicleType.values().length,
                    ((Parent) node(scene, "vehicleList")).getChildrenUnmodifiable().size());
        });
    }

    @Test void sharesAreCheckedWhileTheyAreTyped() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "tab-VEHICLES");
            type(scene, "share-CAR", "90");
            assertEquals("90 %", text(scene, "shareTotal"));
            assertTrue(node(scene, "shareTotal").getPseudoClassStates().contains(INVALID));
            assertEquals(List.of("The vehicle shares add up to 90 %. Add 10 % to reach 100 %."), problems(scene));
            assertEquals("A mix of your own.", text(scene, "vehicleNote"));
            for (VehiclePreset preset : VehiclePreset.values()) assertFalse(selected(scene, "fleet-" + preset));

            type(scene, "share-TRICYCLE", "-10");
            assertEquals("-10", ((TextField) node(scene, "share-TRICYCLE")).getText(), "typing is not interrupted");
            assertTrue(node(scene, "share-TRICYCLE").getPseudoClassStates().contains(INVALID));
            assertTrue(onScreen(node(scene, "share-advice-TRICYCLE")));
            assertTrue(node(scene, "applyRoadButton").isDisabled());

            type(scene, "share-TRICYCLE", "10");
            assertFalse(onScreen(node(scene, "share-advice-TRICYCLE")));
            assertFalse(node(scene, "shareTotal").getPseudoClassStates().contains(INVALID));
            press(scene, "applyRoadButton");
            assertEquals(new VehicleMix(Map.of(VehicleType.CAR, 90, VehicleType.TRICYCLE, 10)),
                    roads(scene).applied().vehicles());
            assertEquals("Custom mix", text(scene, "vehiclesName"));
        });
    }

    private static String typed(Scene scene, String id) {
        return ((TextField) node(scene, id)).getText();
    }

    @ParameterizedTest
    @CsvSource({"laneWidthField, laneWidthAdvice", "cornerRadiusField, cornerRadiusAdvice"})
    void theSameRoadPresetReplacesAMeasurementThatCannotBeUsed(String field, String advice) throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            String usual = typed(scene, field);
            assertTrue(selected(scene, "preset-STANDARD_URBAN"));
            type(scene, field, "wide");
            for (RoadPreset preset : RoadPreset.values()) assertFalse(selected(scene, "preset-" + preset));

            press(scene, "tab-VEHICLES", "tab-ROAD");
            assertEquals("wide", typed(scene, field), "changing tabs keeps it");
            assertTrue(onScreen(node(scene, advice)));

            press(scene, "preset-STANDARD_URBAN");
            assertEquals(usual, typed(scene, field));
            assertTrue(selected(scene, "preset-STANDARD_URBAN"));
            assertFalse(onScreen(node(scene, advice)));
            assertFalse(node(scene, field).getPseudoClassStates().contains(INVALID));
            assertEquals(List.of(), problems(scene));
            assertFalse(node(scene, "applyRoadButton").isDisabled());
        });
    }

    @Test void theSameVehiclePresetReplacesAShareThatCannotBeUsed() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            type(scene, "laneWidthField", "wide");
            press(scene, "tab-VEHICLES", "fleet-ALL_TYPES");
            assertTrue(selected(scene, "fleet-ALL_TYPES"));
            type(scene, "share-BUS", "-5");
            for (VehiclePreset preset : VehiclePreset.values()) assertFalse(selected(scene, "fleet-" + preset));

            press(scene, "tab-ROAD", "tab-VEHICLES");
            assertEquals("-5", typed(scene, "share-BUS"), "changing tabs keeps it");
            assertTrue(onScreen(node(scene, "share-advice-BUS")));

            press(scene, "fleet-ALL_TYPES");
            assertEquals("5", typed(scene, "share-BUS"));
            assertTrue(selected(scene, "fleet-ALL_TYPES"));
            assertFalse(onScreen(node(scene, "share-advice-BUS")));
            assertFalse(node(scene, "share-BUS").getPseudoClassStates().contains(INVALID));
            assertFalse(node(scene, "shareTotal").getPseudoClassStates().contains(INVALID));
            assertEquals("wide", typed(scene, "laneWidthField"), "the road's text is not the vehicles' to replace");
            assertTrue(node(scene, "applyRoadButton").isDisabled());
        });
    }

    @Test void theVehiclesAreKeptOnReopeningAndUndone() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "tab-VEHICLES", "fleet-CITY_STREETS", "applyRoadButton");
            VehicleMix applied = VehiclePreset.CITY_STREETS.mix();
            type(scene, "share-CAR", "31");
            type(scene, "share-SUV", "many");
            press(scene, "closeRoadButton");
            assertMode(scene, Mode.APPLIED);
            assertEquals(applied, roads(scene).applied().vehicles(), "the broken draft changed nothing");
            assertEquals("City streets", text(scene, "vehiclesName"));

            press(scene, "returnButton", "roadEditorToggle");
            assertTrue(selected(scene, "tab-VEHICLES"));
            assertTrue(onScreen(node(scene, "vehicleEditorScroll")));
            assertEquals("31", ((TextField) node(scene, "share-CAR")).getText());
            assertEquals("many", ((TextField) node(scene, "share-SUV")).getText());
            assertTrue(node(scene, "applyRoadButton").isDisabled());

            press(scene, "undoRoadButton");
            assertEquals("30", ((TextField) node(scene, "share-CAR")).getText());
            assertEquals("12", ((TextField) node(scene, "share-SUV")).getText());
            assertTrue(selected(scene, "fleet-CITY_STREETS"));
            assertEquals("Applied", text(scene, "editorStatus"));
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1280,640", "1010,490", "1008,488"})
    void theDemandFitsInTheSameSpaceAtEverySize(double width, double height) throws Exception {
        run(() -> {
            Scene scene = editing(width, height);
            Bounds preview = bounds(scene, "viewportHost");
            press(scene, "tab-DEMAND");
            assertEquals(preview, bounds(scene, "viewportHost"), "the preview keeps its space");
            assertTrue(onScreen(node(scene, "demandEditorScroll")));
            assertFalse(onScreen(node(scene, "roadEditorScroll")));
            assertFits(scene, "demand");
            for (DemandField field : DemandField.values()) type(scene, "demand-" + field, "none");
            assertEquals(DemandField.values().length, problems(scene).size());
            assertFits(scene, "demand-problems");
            for (String id : List.of("closeRoadButton", "tab-DEMAND", "applyRoadButton", "undoRoadButton"))
                assertTrue(bounds(scene, "roadDrawer").contains(bounds(scene, id)), id + " never scrolls away");
            for (String id : List.of("runButton", "returnButton"))
                assertTrue(bounds(scene, "roadSummary").contains(bounds(scene, id)), id);
        });
    }

    @Test void demandIsCheckedForEachArmAppliedAndUndone() throws Exception {
        run(() -> {
            Scene scene = editing(1536, 793);
            press(scene, "tab-DEMAND", "applyRoadButton", "demand-arm-EAST");
            assertEquals("5", typed(scene, "demand-QUEUE"));
            type(scene, "demand-QUEUE", "61");
            assertEquals(List.of("East, vehicles waiting at the start: enter a whole number from 0 to 60."),
                    problems(scene));
            assertTrue(node(scene, "demand-QUEUE").getPseudoClassStates().contains(INVALID));
            assertTrue(node(scene, "applyRoadButton").isDisabled());
            assertTrue(node(scene, "runButton").isDisabled(), "not what is applied");

            press(scene, "demand-arm-NORTH");
            assertEquals("8", typed(scene, "demand-QUEUE"));
            assertFalse(onScreen(node(scene, "demand-advice-QUEUE")));
            press(scene, "demand-arm-EAST");
            assertEquals("61", typed(scene, "demand-QUEUE"), "kept for its own arm");
            type(scene, "demand-QUEUE", "12");
            assertEquals(List.of(), problems(scene));

            type(scene, "demand-LEFT", "40");
            assertEquals("120 %", text(scene, "turnShareTotal"));
            assertEquals(List.of("The turn shares from East add up to 120 %. Take away 20 % to reach 100 %."),
                    problems(scene));
            press(scene, "usualSharesButton");
            assertEquals("20", typed(scene, "demand-LEFT"));
            type(scene, "demand-SEED", "1234");
            press(scene, "applyRoadButton");
            assertEquals(12, roads(scene).applied().demand().arm(Approach.EAST).queue());
            assertEquals(1234, roads(scene).applied().demand().seed());

            type(scene, "demand-SEED", "x");
            press(scene, "undoRoadButton");
            assertEquals("1234", typed(scene, "demand-SEED"));
            assertEquals("Applied", text(scene, "editorStatus"));
        });
    }

    /** Focus needs a real window. The last share is far below the first screen of a small one. */
    @Test void theKeyboardReachesEveryShare() throws Exception {
        run(() -> {
            var stage = new Stage();
            Scene scene = scene(1008, 488);
            stage.setScene(scene);
            stage.show();
            try {
                press(scene, "roadEditorToggle");
                node(scene, "tab-ROAD").requestFocus();
                key(scene, KeyCode.RIGHT);
                assertEquals("tab-VEHICLES", scene.getFocusOwner().getId());
                assertEquals(Tab.VEHICLES, model(scene).tab());

                node(scene, "share-CAR").requestFocus();
                for (VehicleType type : VehicleType.values()) {
                    assertEquals("share-" + type, scene.getFocusOwner().getId());
                    if (type != VehicleType.BICYCLE) key(scene, KeyCode.TAB);
                }
                Bounds last = bounds(scene, "share-BICYCLE");
                assertTrue(bounds(scene, "vehicleEditorScroll").contains(last.getCenterX(), last.getCenterY()),
                        "scrolled into view");
            } finally {
                stage.close();
            }
        });
    }

    private static void key(Scene scene, KeyCode code) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(type, "", "", code, false, false, false, false));
        finishTransitions(scene);
        layout(scene);
    }

    /** Focus needs a real window. */
    @Test void theKeyboardIsEnoughToEditApplyAndLeave() throws Exception {
        run(() -> {
            var stage = new Stage();
            Scene scene = scene(1200, 650);
            stage.setScene(scene);
            stage.show();
            try {
                node(scene, "roadEditorToggle").requestFocus();
                key(scene, KeyCode.SPACE);
                assertMode(scene, Mode.EDITING);
                assertEquals("roadEditorToggle", scene.getFocusOwner().getId(), "opening keeps the focus");
                node(scene, "analyticsToggle").requestFocus();
                key(scene, KeyCode.TAB);
                assertEquals("closeRoadButton", scene.getFocusOwner().getId(), "the editor comes after the top bar");

                node(scene, "arm-NORTH").requestFocus();
                key(scene, KeyCode.RIGHT);
                assertEquals("arm-EAST", scene.getFocusOwner().getId());
                assertEquals(Approach.EAST, model(scene).arm());

                node(scene, "permit-0-LEFT").requestFocus();
                key(scene, KeyCode.SPACE);
                assertFalse(model(scene).draft().road().arm(Approach.EAST).inbound().getFirst()
                        .targets().containsKey(Turn.LEFT));
                assertEquals("permit-0-LEFT", scene.getFocusOwner().getId(), "editing keeps the focus");

                node(scene, "applyRoadButton").requestFocus();
                key(scene, KeyCode.SPACE);
                assertNotNull(roads(scene).applied());
                node(scene, "closeRoadButton").requestFocus();
                key(scene, KeyCode.SPACE);
                assertMode(scene, Mode.APPLIED);
                assertEquals("roadEditorToggle", scene.getFocusOwner().getId(), "not lost with the editor");
                node(scene, "returnButton").requestFocus();
                key(scene, KeyCode.SPACE);
                assertMode(scene, Mode.TRAFFIC);
                assertEquals("roadEditorToggle", scene.getFocusOwner().getId());
            } finally {
                stage.close();
            }
        });
    }
}
