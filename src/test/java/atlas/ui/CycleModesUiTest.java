package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.PhaseInterval;
import atlas.road.Point;
import atlas.road.RoadPreset;
import atlas.simulation.AdaptivePlan;
import atlas.simulation.CompletedCycle;
import atlas.simulation.CycleMode;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.VehiclePreset;
import atlas.ui.viewport.View;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.event.Event;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Choosing what an applied road does when a cycle ends, and what the dashboard then shows. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class CycleModesUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots", "m57-cycles");
    private static final long SECOND = 1_000_000_000L;
    private static final long FRAME = 16_666_667;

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

    /** The default road and demand with cars only. */
    private static Scene running(double width, double height) throws Exception {
        Scene scene = scene(width, height);
        press(scene, "roadEditorToggle", "applyRoadButton", "runButton");
        return scene;
    }

    /** The demonstration of the handoff, in its second cycle. */
    private static Scene secondAdaptiveCycle(double width, double height) throws Exception {
        Scene scene = scene(width, height);
        press(scene, "roadEditorToggle", "preset-" + RoadPreset.MAJOR_INTERSECTION, "tab-VEHICLES",
                "fleet-" + VehiclePreset.ALL_TYPES, "applyRoadButton", "runButton", "cycles-ADAPTIVE", "playButton");
        toCycle(scene, 1);
        return scene;
    }

    private static void toCycle(Scene scene, int index) {
        for (int i = 0; i < 60 && playback(scene).cycleIndex() < index; i++) demo(scene).elapsed(10 * SECOND);
        assertEquals(index, playback(scene).cycleIndex());
        layout(scene);
    }

    private static TrafficDemo demo(Scene scene) {
        return controller(scene).demo();
    }

    private static DemoPlayback playback(Scene scene) {
        return demo(scene).playback();
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent()) if (!at.isVisible()) return false;
        return true;
    }

    private static boolean chosen(Scene scene, CycleMode mode) {
        return ((RadioButton) node(scene, "cycles-" + mode)).isSelected();
    }

    private static List<String> cells(Scene scene) {
        return node(scene, "allocationTable").lookupAll(".table-cell-text").stream()
                .map(cell -> ((Labeled) cell).getText()).toList();
    }

    private static List<Labeled> labels(Scene scene, String id) {
        return node(scene, id).lookupAll(".label").stream().map(Labeled.class::cast).toList();
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    /** Compares every number on the cards with the plan that is playing. */
    private static void assertShowsThePlan(Scene scene) {
        AdaptivePlan plan = playback(scene).adaptivePlan().orElseThrow();
        List<String> expected = new ArrayList<>();
        for (PhaseInterval phase : playback(scene).plan().intervals()) {
            int queue = plan.lanes().stream().filter(lane -> lane.lane().phase().label().equals(phase.label()))
                    .mapToInt(AdaptivePlan.Lane::queue).sum();
            expected.addAll(List.of(phase.label(), "" + queue, oneDecimal(phase.score()),
                    oneDecimal(phase.greenSeconds())));
        }
        assertEquals(expected, cells(scene));
        assertEquals(MeasuredInputs.basis(plan), text(scene, "basisLabel"));
        assertEquals(MeasuredInputs.window(plan, playback(scene).previousCycle()), text(scene, "windowLabel"));
        List<String> lines = new ArrayList<>();
        for (AdaptivePlan.Lane lane : plan.lanes()) {
            lines.add(lane.lane().label());
            lines.addAll(MeasuredInputs.lines(lane));
        }
        assertEquals(lines, labels(scene, "laneMeasurements").stream().map(Labeled::getText).toList());
    }

    private static void save(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++) copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name + ".png").toFile());
    }

    @Test void onlyAnAppliedRoadHasTheChoiceAndStartsWithASingleCycle() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            assertFalse(onScreen(node(scene, "cycleModes")), "at startup");
            press(scene, "playButton");
            assertFalse(onScreen(node(scene, "cycleModes")), "T12");
            press(scene, "roadLayouts");
            assertFalse(onScreen(node(scene, "cycleModes")), "Advanced");
            press(scene, "roadEditorToggle", "applyRoadButton", "runButton");
            assertTrue(onScreen(node(scene, "cycleModes")));
            assertTrue(chosen(scene, CycleMode.SINGLE));
            assertEquals("Cycle timeline", text(scene, "timelineTitle"));
            assertFalse(onScreen(node(scene, "measuredCard")), "nothing is measured");
            demo(scene).elapsed(300 * SECOND);
            assertEquals(State.COMPLETE, playback(scene).state());

            press(scene, "cycles-ADAPTIVE");
            assertTrue(onScreen(node(scene, "measuredCard")));
            press(scene, "roadLayouts");
            assertFalse(onScreen(node(scene, "cycleModes")), "Advanced again");
            assertFalse(onScreen(node(scene, "measuredCard")));
            assertEquals("Queue-only demand", text(scene, "scoringTitleLabel"));
            press(scene, "roadLayouts");
            assertEquals("Cycle timeline", text(scene, "timelineTitle"));
            assertEquals("D03  /  Experimental", text(scene, "scoringTitleLabel"));
        });
    }

    @Test void anotherModeStartsPausedAtZeroAndLeavesEverythingElse() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            var view = new View(2, new Point(5, -5));
            controller(scene).viewport().setView(view);
            press(scene, "speedButton", "controlsToggle");
            var start = playback(scene).vehicles();
            demo(scene).elapsed(5 * SECOND);
            for (CycleMode mode : List.of(CycleMode.ADAPTIVE, CycleMode.FIXED, CycleMode.SINGLE)) {
                press(scene, "cycles-" + mode);
                assertEquals(mode, demo(scene).mode());
                assertEquals(State.PAUSED, playback(scene).state());
                assertEquals(0, playback(scene).nanos());
                assertEquals(start, playback(scene).vehicles(), "the same traffic");
                assertEquals(2, playback(scene).speed());
                assertEquals(view, controller(scene).viewport().view());
                assertTrue(controller(scene).panels().controlsOpenProperty().get());
                press(scene, "playButton");
                demo(scene).elapsed(5 * SECOND);
                press(scene, "cycles-" + mode);
                assertEquals(10 * SECOND, playback(scene).nanos(), "choosing it again changes nothing");
                assertEquals(State.PLAYING, playback(scene).state());
            }
        });
    }

    @Test void theModeAndTheRunSurviveTheEditor() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "cycles-FIXED", "playButton");
            toCycle(scene, 1);
            long before = playback(scene).nanos();
            press(scene, "roadEditorToggle", "closeRoadButton", "runButton");
            assertEquals(before, playback(scene).nanos());
            assertEquals(State.PLAYING, playback(scene).state());
            assertEquals("Cycle 2", text(scene, "timelineTitle"));
            assertTrue(chosen(scene, CycleMode.FIXED));
        });
    }

    @Test void theFixedModeCountsCyclesAndKeepsItsPlan() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "cycles-FIXED", "playButton");
            assertEquals("Cycle 1", text(scene, "timelineTitle"));
            List<String> cells = cells(scene);
            toCycle(scene, 2);
            assertEquals("Cycle 3", text(scene, "timelineTitle"));
            assertEquals(cells, cells(scene));
            assertEquals("Queue-only demand", text(scene, "scoringTitleLabel"));
            assertFalse(onScreen(node(scene, "measuredCard")));
            DemoPlayback playback = playback(scene);
            assertEquals(PlaybackBarController.time(Math.round(playback.cycleSeconds() * 1e9)) + "  /  "
                    + String.format(Locale.ROOT, "%.2f s", playback.plan().cycleSeconds() + playback.overrunSeconds()),
                    text(scene, "timeLabel"), "of this cycle");
            assertTrue(playback.cycleSeconds() < playback.seconds());
        });
    }

    @Test void theAdaptiveModeShowsWhatEachPlanIsBasedOn() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "cycles-ADAPTIVE");
            assertShowsThePlan(scene);
            assertEquals("Queue-only fallback", text(scene, "scoringTitleLabel"));
            assertEquals("First cycle", text(scene, "sensitivityLabel"));
            assertTrue(text(scene, "basisLabel").contains("no previous complete cycle"));
            List<String> first = cells(scene);

            press(scene, "playButton");
            toCycle(scene, 1);
            assertEquals("Cycle 2", text(scene, "timelineTitle"));
            assertShowsThePlan(scene);
            assertEquals("D03  /  Experimental", text(scene, "scoringTitleLabel"));
            CompletedCycle before = playback(scene).previousCycle().orElseThrow();
            assertTrue(text(scene, "windowLabel").startsWith(
                    String.format(Locale.ROOT, "Cycle 1 took %.2f s", before.realizedSeconds())));
            assertPlayheadAndBlocksFollowThePlan(scene);

            press(scene, "restartButton");
            assertEquals("Cycle 1", text(scene, "timelineTitle"));
            assertEquals(first, cells(scene));
            assertShowsThePlan(scene);
            assertEquals("Queue-only fallback", text(scene, "scoringTitleLabel"));
            assertPlayheadAndBlocksFollowThePlan(scene);
        });
    }

    private static void assertPlayheadAndBlocksFollowThePlan(Scene scene) {
        Bounds track = bounds(scene, "cycleTrack");
        var plan = playback(scene).plan();
        double perSecond = track.getWidth() / plan.cycleSeconds();
        List<Node> blocks = new ArrayList<>(node(scene, "cycleTrack").lookupAll(".phase-block"));
        assertEquals(plan.intervals().size(), blocks.size());
        for (int i = 0; i < blocks.size(); i++)
            assertEquals(track.getMinX() + plan.intervals().get(i).greenEnd() * perSecond,
                    blocks.get(i).localToScene(blocks.get(i).getLayoutBounds()).getMaxX(), 1, "block " + i);
        Node playhead = node(scene, "cycleTrack").lookup(".playhead");
        assertEquals(track.getMinX() + playback(scene).planSeconds() * perSecond,
                playhead.localToScene(playhead.getLayoutBounds()).getCenterX(), 0.5);
    }

    @Test void whatBelongsToAPlanIsWrittenOncePerCycle() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "cycles-ADAPTIVE", "playButton");
            toCycle(scene, 1);
            int[] changes = {0};
            List<Labeled> written = new ArrayList<>(labels(scene, "measuredCard"));
            written.addAll(labels(scene, "allocationTable"));
            written.forEach(label -> label.textProperty().addListener((property, was, now) -> changes[0]++));
            List<Node> blocks = List.copyOf(node(scene, "cycleTrack").lookupAll(".phase-block"));
            String time = text(scene, "timeLabel");
            for (int i = 0; i < 30; i++) demo(scene).elapsed(FRAME);
            layout(scene);
            assertNotEquals(time, text(scene, "timeLabel"));
            assertEquals(0, changes[0]);
            assertEquals(blocks, List.copyOf(node(scene, "cycleTrack").lookupAll(".phase-block")));

            List<Labeled> lanes = labels(scene, "laneMeasurements");
            toCycle(scene, 2);
            assertTrue(changes[0] > 0);
            assertEquals(lanes, labels(scene, "laneMeasurements"), "the labels stay, only their text changes");
            assertShowsThePlan(scene);
        });
    }

    @Test void aLongGapBetweenFramesIsOnlyCutShortWhileCyclesRepeat() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            demo(scene).frame(3600 * SECOND);
            assertEquals(State.COMPLETE, playback(scene).state(), "a single cycle ends by itself");
            for (CycleMode mode : List.of(CycleMode.FIXED, CycleMode.ADAPTIVE)) {
                press(scene, "cycles-" + mode, "playButton");
                demo(scene).frame(FRAME);
                assertEquals(FRAME, playback(scene).nanos(), "usual frames count in full");
                demo(scene).frame(3600 * SECOND);
                assertEquals(FRAME + TrafficDemo.LONGEST_FRAME, playback(scene).nanos());
                demo(scene).elapsed(10 * SECOND);
                assertEquals(FRAME + TrafficDemo.LONGEST_FRAME + 10 * SECOND, playback(scene).nanos(),
                        "time that is passed in is never cut");
                press(scene, "restartButton", "stepButton");
                assertEquals(SECOND, playback(scene).nanos());
            }
        });
    }

    private static void key(Scene scene, KeyCode code) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(type, "", "", code, false, false, false, false));
        layout(scene);
    }

    /** Focus needs a real window. */
    @Test void theKeyboardReachesAndChangesTheMode() throws Exception {
        Stage stage = on(() -> {
            var window = new Stage();
            window.setScene(scene(1280, 700));
            window.show();
            return window;
        });
        try {
            run(() -> {
                Scene scene = stage.getScene();
                press(scene, "roadEditorToggle", "applyRoadButton", "runButton");
                node(scene, "speedButton").requestFocus();
                key(scene, KeyCode.TAB);
                assertEquals("cycles-SINGLE", scene.getFocusOwner().getId());
                assertTrue(demo(scene).clockRunning());
                key(scene, KeyCode.RIGHT);
                assertEquals(CycleMode.FIXED, demo(scene).mode());
                assertEquals("cycles-FIXED", scene.getFocusOwner().getId(), "keeps the focus");
                assertFalse(demo(scene).clockRunning(), "waits for Play");
                key(scene, KeyCode.RIGHT);
                assertEquals(CycleMode.ADAPTIVE, demo(scene).mode());
                assertTrue(node(scene, "statusSidebar").isFocusTraversable(), "its measurements can be scrolled");
                for (CycleMode mode : CycleMode.values())
                    assertTrue(node(scene, "cycles-" + mode).getAccessibleText().length() > 20);
            });
        } finally {
            run(stage::close);
        }
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1010,490"})
    void everythingFitsWithAnyPanelsOpen(double width, double height) throws Exception {
        run(() -> {
            Scene scene = secondAdaptiveCycle(width, height);
            String size = (int) width + "x" + (int) height;
            for (int state = 0; state < 4; state++) {
                String panels = new String[] {"closed", "controls", "analytics", "both"}[state];
                controller(scene).panels().controlsOpenProperty().set((state & 1) == 1);
                controller(scene).panels().analyticsOpenProperty().set(state >= 2);
                finishTransitions(scene);
                layout(scene);
                var sidebar = (ScrollPane) node(scene, "statusSidebar");
                sidebar.setVvalue(0);
                layout(scene);
                save(scene, "adaptive-" + size + "-" + panels);
                assertFits(scene, size + " " + panels);

                assertTrue(sidebar.isFocusTraversable(), "the keyboard can scroll it");
                sidebar.setVvalue(1);
                layout(scene);
                save(scene, "adaptive-" + size + "-" + panels + "-end");
                Node last = ((Pane) node(scene, "laneMeasurements")).getChildren().getLast();
                Bounds end = last.localToScene(last.getLayoutBounds());
                Bounds area = bounds(scene, "statusSidebar");
                assertTrue(onScreen(last));
                assertTrue(end.getMaxY() <= area.getMaxY() + 0.5 && end.getMaxY() > area.getMinY()
                        && end.getMaxX() <= area.getMaxX() + 0.5, panels + ": the last lane can be reached");
            }
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1010,490"})
    void theOtherModesFitToo(double width, double height) throws Exception {
        run(() -> {
            Scene scene = running(width, height);
            String size = (int) width + "x" + (int) height;
            demo(scene).elapsed(300 * SECOND);
            layout(scene);
            assertEquals("Play again", text(scene, "playButton"));
            save(scene, "single-" + size);
            assertFits(scene, size + " single");
            press(scene, "cycles-FIXED", "playButton");
            toCycle(scene, 1);
            save(scene, "fixed-" + size);
            assertFits(scene, size + " fixed");
        });
    }

    private static void assertFits(Scene scene, String where) {
        var window = new BoundingBox(-0.5, -0.5, scene.getWidth() + 1, scene.getHeight() + 1);
        for (String id : List.of("topBar", "viewportHost", "statusSidebar", "playbackCard"))
            assertTrue(window.contains(bounds(scene, id)), where + " " + id);
        for (String id : List.of("restartButton", "cycleModes", "modeLabel", "noteLabel", "timeLabel", "cycleTrack"))
            assertTrue(bounds(scene, "playbackCard").contains(bounds(scene, id)), where + " " + id);
        assertTrue(bounds(scene, "speedButton").getMaxX() <= bounds(scene, "cycleModes").getMinX(), where);
        assertTrue(bounds(scene, "cycleModes").getMaxX() <= bounds(scene, "modeLabel").getMinX(), where);
        for (Node found : scene.getRoot().lookupAll("*"))
            if (found instanceof Labeled label && onScreen(label) && label.getText() != null
                    && label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText(), where);
    }
}
