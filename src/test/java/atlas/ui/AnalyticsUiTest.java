package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.DemoPlayback;
import atlas.simulation.PhaseScheme;
import atlas.simulation.PlanExplanation;
import atlas.simulation.RunEvent;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.TrafficAnalytics;
import atlas.simulation.TrafficTotals;
import atlas.simulation.VehiclePreset;
import atlas.simulation.VehicleTrip;
import atlas.ui.AnalyticsController.View;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Analytics Studio while an applied road runs: its five views against what the simulation has recorded. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class AnalyticsUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots", "m58-analytics");
    private static final long SECOND = 1_000_000_000L;
    private static final long TENTH = SECOND / 10;
    private static final Map<View, String> SCROLLS = Map.of(View.OVERVIEW, "overviewScroll",
            View.PERFORMANCE, "performanceScroll", View.ALGORITHM, "algorithmScroll",
            View.VEHICLES, "vehiclesScroll", View.EVENTS, "eventsScroll");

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

    /** The default road and demand with cars only, playing from the start with Analytics Studio open. */
    private static Scene running(double width, double height) throws Exception {
        Scene scene = scene(width, height);
        press(scene, "roadEditorToggle", "applyRoadButton", "runButton");
        panels(scene, false, true);
        return scene;
    }

    /** All vehicle types on the major intersection, in the second adaptive cycle. */
    private static void runSecondAdaptiveCycle(Scene scene) {
        press(scene, "roadEditorToggle", "preset-" + RoadPreset.MAJOR_INTERSECTION, "tab-VEHICLES",
                "fleet-" + VehiclePreset.ALL_TYPES, "applyRoadButton", "runButton", "cycles-ADAPTIVE", "playButton");
        toCycle(scene, 1);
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

    private static TrafficAnalytics analytics(Scene scene) {
        return playback(scene).analytics().orElseThrow();
    }

    private static PlanExplanation explanation(Scene scene) {
        return playback(scene).explanation().orElseThrow();
    }

    private static String text(Scene scene, String id) {
        return ((Labeled) node(scene, id)).getText();
    }

    private static String format(String format, Object... values) {
        return String.format(Locale.ROOT, format, values);
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent()) if (!at.isVisible()) return false;
        return true;
    }

    private static List<Labeled> cells(Scene scene, String table) {
        return ((Pane) node(scene, table)).getChildren().stream()
                .filter(cell -> cell.isVisible() && cell.getStyleClass().contains("analytics-cell"))
                .map(Labeled.class::cast).toList();
    }

    private static List<List<String>> rows(Scene scene, String table, int columns) {
        List<String> cells = cells(scene, table).stream().map(Labeled::getText).toList();
        assertEquals(0, cells.size() % columns, table);
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < cells.size(); i += columns) rows.add(cells.subList(i, i + columns));
        return rows;
    }

    private static String currentTime(Scene scene) {
        return format("Cycle %d, up to %.2f s", playback(scene).cycleIndex() + 1, analytics(scene).seconds());
    }

    private static ScrollPane scroll(Scene scene, View view) {
        return (ScrollPane) node(scene, SCROLLS.get(view));
    }

    private static void save(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++) copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name + ".png").toFile());
    }

    @Test void onlyAnAppliedRoadReplacesTheEmptyStudio() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            var studio = (ScrollPane) node(scene, "analyticsStudio");
            Node empty = studio.getContent();
            press(scene, "analyticsToggle", "playButton");
            demo(scene).elapsed(5 * SECOND);
            assertSame(empty, studio.getContent(), "T12");
            press(scene, "roadLayouts", "playButton");
            assertSame(empty, studio.getContent(), "Advanced");

            press(scene, "roadEditorToggle", "applyRoadButton", "runButton", "analyticsToggle");
            assertEquals("analyticsViews", studio.getContent().getId());
            assertTrue(((RadioButton) node(scene, "analytics-OVERVIEW")).isSelected());
            press(scene, "roadLayouts");
            assertSame(empty, studio.getContent(), "Advanced again");
            assertTrue(onScreen(node(scene, "greenTimeCard")));
            press(scene, "roadLayouts");
            assertSame(empty, studio.getContent(), "T12 again");
        });
    }

    @Test void theOverviewAddsUpAndShowsThePlannedGreens() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            runSecondAdaptiveCycle(scene);
            panels(scene, false, true);
            assertEquals(currentTime(scene), text(scene, "analyticsTime"));
            List<List<String>> rows = rows(scene, "trafficTable", 7);
            assertEquals(5, rows.size(), "all and four approaches");
            assertEquals(numbers(analytics(scene).all()), rows.getFirst().subList(1, 7));
            assertEquals(numbers(analytics(scene).approaches().get(Approach.NORTH)), rows.get(1).subList(1, 7));
            assertEquals(List.of("All", "North", "East", "South", "West"),
                    rows.stream().map(List::getFirst).toList());
            for (List<String> row : rows) {
                long[] n = row.stream().skip(1).mapToLong(cell -> Long.parseLong(cell.replace(",", ""))).toArray();
                assertEquals(n[0], n[1] + n[2] + n[3], "generated = outside + on road + completed");
                assertEquals(n[5], n[1] + n[4], "queued = outside + slow");
            }
            assertTrue(text(scene, "trafficNote").contains("Queued now = outside + slow"));
            assertEquals(format("Throughput %,.0f vehicles/h", analytics(scene).throughputPerHour().orElseThrow()),
                    text(scene, "throughputLabel"));

            List<Node> bars = List.copyOf(node(scene, "greenRows").lookupAll(".green-bar"));
            List<Node> values = List.copyOf(node(scene, "greenRows").lookupAll(".green-value"));
            var greens = playback(scene).plan().intervals();
            assertEquals(greens.size(), bars.size());
            for (int i = 0; i < greens.size(); i++) {
                assertEquals(format("%.1f s", greens.get(i).greenSeconds()), ((Labeled) values.get(i)).getText());
                double track = ((Region) bars.get(i).getParent()).getWidth();
                assertEquals(track * greens.get(i).greenSeconds() / explanation(scene).greenBudget(),
                        ((Region) bars.get(i)).getWidth(), 1);
            }
        });
    }

    private static List<String> numbers(TrafficTotals totals) {
        return List.of(format("%,d", totals.generated()), format("%,d", totals.waitingOutside()),
                format("%,d", totals.onRoad()), format("%,d", totals.completed()), format("%,d", totals.slowNow()),
                format("%,d", totals.waitingOutside() + totals.slowNow()));
    }

    @Test void performanceHasNoTripTimesUntilSomeoneCompletes() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "analytics-PERFORMANCE");
            assertEquals("No vehicle has completed its trip yet.", text(scene, "tripNote"));
            assertEquals(List.of(List.of("Travel time", "—", "—", "—"), List.of("Delay", "—", "—", "—")),
                    rows(scene, "tripTable", 4));

            demo(scene).elapsed(60 * SECOND);
            layout(scene);
            TrafficTotals all = analytics(scene).all();
            var sample = analytics(scene).sample();
            assertTrue(all.completed() > 0);
            assertEquals(List.of(
                    List.of("Travel time", format("%.1f s", all.meanTravelSeconds().orElseThrow()),
                            format("%.1f s", sample.travelP50().orElseThrow()),
                            format("%.1f s", sample.travelP95().orElseThrow())),
                    List.of("Delay", format("%.1f s", all.meanDelaySeconds().orElseThrow()),
                            format("%.1f s", sample.delayP50().orElseThrow()),
                            format("%.1f s", sample.delayP95().orElseThrow()))), rows(scene, "tripTable", 4));
            List<List<String>> times = rows(scene, "timeTable", 3);
            assertEquals(format("%,.1f s", all.externalWaitSeconds()), times.get(0).get(1));
            assertEquals(format("%,.1f s", all.slowSeconds()), times.get(1).get(1));
            assertEquals(format("%,.1f s", all.stoppedSeconds()), times.get(2).get(1));
            assertEquals(format("%,d", all.stops()), times.get(4).get(1));
            assertTrue(text(scene, "tripNote").contains(all.completed() + " completed trips"));
            assertTrue(text(scene, "tripNote").contains("at most the latest 1,000"));
            assertTrue(text(scene, "timeNote").contains("not a stop"));
        });
    }

    @Test void theAlgorithmViewExplainsTheChosenPhaseInEveryMode() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "analytics-ALGORITHM");
            for (String mode : List.of("SINGLE", "FIXED")) {
                press(scene, "cycles-" + mode);
                assertTrue(text(scene, "planBasis").startsWith("Planned once from the starting queue."), mode);
                assertExplains(scene, 0);
            }
            press(scene, "cycles-ADAPTIVE", "explain-2", "playButton");
            assertTrue(text(scene, "planBasis").startsWith("Queue-only fallback for every lane: no previous"));
            assertExplains(scene, 2);
            toCycle(scene, 1);
            assertTrue(text(scene, "planBasis").startsWith("D03, experimental."));
            assertExplains(scene, 2);
            assertEquals("Highest lane score, weight 0.7", rows(scene, "scoreTable", 2).getFirst().getFirst());
            press(scene, "explain-0");
            assertExplains(scene, 0);
        });
    }

    private static void assertExplains(Scene scene, int index) {
        assertTrue(((RadioButton) node(scene, "explain-" + index)).isSelected());
        PlanExplanation.Phase phase = explanation(scene).phases().get(index);
        String green = format("%.1f", phase.interval().greenSeconds());
        List<List<String>> lanes = rows(scene, "laneTable", 6);
        assertEquals(phase.lanes().stream().map(lane -> "" + lane.queue()).toList(),
                lanes.stream().map(row -> row.get(1)).toList());
        assertEquals(phase.lanes().stream().map(lane -> format("%.2f", lane.score())).toList(),
                lanes.stream().map(List::getLast).toList());
        List<List<String>> scores = rows(scene, "scoreTable", 2);
        assertEquals(List.of("Green for this phase", green + " s"), scores.getLast());
        assertEquals(format("%,.2f", phase.interval().score()), scores.get(scores.size() - 2).getLast());
        List<List<String>> rounds = rows(scene, "roundTable", 5);
        assertEquals(explanation(scene).allocation().rounds().size(), rounds.size());
        assertEquals(green, rounds.getLast().get(3));
    }

    @Test void unfinishedVehiclesAreReadPageByPage() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "restartButton", "analytics-VEHICLES");
            assertEquals("1–10 of 26", text(scene, "vehicleRange"), "the usual starting queues");
            assertTrue(node(scene, "vehiclesPrevious").isDisabled());
            assertShowsVehicles(scene, 0);
            press(scene, "vehiclesNext");
            assertEquals("11–20 of 26", text(scene, "vehicleRange"));
            assertShowsVehicles(scene, 10);
            press(scene, "vehiclesNext");
            assertEquals("21–26 of 26", text(scene, "vehicleRange"));
            assertTrue(node(scene, "vehiclesNext").isDisabled());
            assertShowsVehicles(scene, 20);
            press(scene, "vehiclesPrevious", "stepButton");
            assertTrue(text(scene, "vehicleRange").startsWith("11–20 of "), "a step keeps the page");
            press(scene, "restartButton");
            assertEquals("1–10 of 26", text(scene, "vehicleRange"), "a restart does not");
        });
    }

    private static void assertShowsVehicles(Scene scene, int offset) {
        List<VehicleTrip> trips = playback(scene).unfinished(offset, 10).trips();
        List<List<String>> rows = rows(scene, "vehicleTable", 9);
        assertEquals(trips.stream().map(trip -> "" + trip.id()).toList(), rows.stream().map(List::getFirst).toList());
        assertEquals(trips.stream().map(trip -> trip.waitingOutside() ? "Outside" : "On road").toList(),
                rows.stream().map(row -> row.get(3)).toList());
    }

    @Test void sensorCoverageIsOnlyShownWhereItIsMeasured() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            press(scene, "analytics-VEHICLES");
            assertEquals("A single cycle takes no speed samples.", text(scene, "sensorNote"));
            assertFalse(onScreen(node(scene, "sensorTable")));
            for (String mode : List.of("FIXED", "ADAPTIVE")) {
                press(scene, "cycles-" + mode, "playButton");
                demo(scene).elapsed(5 * SECOND);
                layout(scene);
                assertTrue(onScreen(node(scene, "sensorTable")));
                var coverage = playback(scene).coverage();
                assertFalse(coverage.isEmpty());
                List<List<String>> rows = rows(scene, "sensorTable", 6);
                assertEquals(coverage.stream().map(lane -> lane.lane().label()).toList(),
                        rows.stream().map(List::getFirst).toList());
                assertEquals(coverage.stream().map(lane -> lane.speed().validSamples() + " of "
                        + lane.speed().expectedSamples()).toList(), rows.stream().map(row -> row.get(2)).toList());
                assertEquals(mode.equals("ADAPTIVE"), text(scene, "sensorNote").endsWith("The next plan uses them."));
            }
        });
    }

    @Test void theNewestEventComesFirst() throws Exception {
        run(() -> {
            Scene scene = scene(1536, 793);
            runSecondAdaptiveCycle(scene);
            panels(scene, false, true);
            press(scene, "analytics-EVENTS");
            List<RunEvent> events = playback(scene).events().reversed();
            List<List<String>> rows = rows(scene, "eventTable", 6);
            assertEquals(Math.min(Pager.SIZE, events.size()), rows.size());
            for (int i = 0; i < rows.size(); i++) {
                assertEquals("" + (events.get(i).cycle() + 1), rows.get(i).get(1));
                assertEquals(format("%.2f", events.get(i).startSeconds()), rows.get(i).get(3));
            }
            while (!node(scene, "eventsNext").isDisabled()) press(scene, "eventsNext");
            assertTrue(rows(scene, "eventTable", 6).stream().anyMatch(row -> row.getFirst().equals("Fallback")
                    && row.getLast().contains("no previous complete cycle")));

            var before = playback(scene).previousCycle().orElseThrow();
            List<List<String>> cycles = rows(scene, "cycleTable", 3);
            assertEquals(List.of("Planned", "120.00", "120.00"), cycles.get(0));
            assertEquals(format("%.2f", before.realizedSeconds()), cycles.get(1).getLast());
        });
    }

    @Test void valuesFollowAtAModestPaceAndAtOnceAfterEveryAction() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            var time = (Labeled) node(scene, "analyticsTime");
            demo(scene).elapsed(5 * TENTH);
            int[] changes = {0};
            time.textProperty().addListener((property, was, now) -> changes[0]++);
            for (int i = 0; i < 4; i++) demo(scene).elapsed(TENTH);
            assertEquals(0, changes[0], "not for every frame");
            demo(scene).elapsed(TENTH);
            assertEquals(1, changes[0]);
            assertEquals(currentTime(scene), time.getText());

            demo(scene).elapsed(2 * TENTH);
            assertNotEquals(currentTime(scene), time.getText());
            for (String action : List.of("playButton", "stepButton", "nextPhaseButton", "restartButton")) {
                press(scene, action);
                assertEquals(currentTime(scene), time.getText(), action);
            }
            assertEquals("Cycle 1, up to 0.00 s", time.getText());

            press(scene, "playButton");
            demo(scene).elapsed(7 * TENTH);
            press(scene, "cycles-FIXED");
            assertEquals("Cycle 1, up to 0.00 s", time.getText(), "another mode");
            press(scene, "playButton");
            toCycle(scene, 1);
            assertEquals(currentTime(scene), time.getText());
        });
    }

    @Test void aClosedStudioIsLeftAloneAndIsUpToDateWhenItOpens() throws Exception {
        run(() -> {
            Scene scene = running(1536, 793);
            var time = (Labeled) node(scene, "analyticsTime");
            panels(scene, false, false);
            String closed = time.getText();
            demo(scene).elapsed(3 * SECOND);
            demo(scene).elapsed(TENTH);
            assertEquals(closed, time.getText());
            controller(scene).panels().analyticsOpenProperty().set(true);
            assertEquals(currentTime(scene), time.getText(), "before the panel has moved");

            demo(scene).elapsed(TENTH);
            press(scene, "analytics-PERFORMANCE");
            assertEquals(currentTime(scene), time.getText(), "after choosing a view");
        });
    }

    @Test void liveValuesKeepTheScrollPositionTheChoiceAndTheLabels() throws Exception {
        run(() -> {
            Scene scene = running(1010, 490);
            press(scene, "analytics-VEHICLES", "vehiclesNext");
            ScrollPane scroll = scroll(scene, View.VEHICLES);
            scroll.setVvalue(0.5);
            layout(scene);
            List<Labeled> cells = cells(scene, "vehicleTable");
            List<String> before = cells.stream().map(Labeled::getText).toList();
            for (int i = 0; i < 20; i++) demo(scene).elapsed(TENTH);
            layout(scene);
            assertNotEquals(before, cells.stream().map(Labeled::getText).toList());
            assertEquals(cells, cells(scene, "vehicleTable"), "only their text changes");
            assertEquals(0.5, scroll.getVvalue(), 1e-6);
            assertTrue(text(scene, "vehicleRange").startsWith("11–20 of "));
            assertTrue(((RadioButton) node(scene, "analytics-VEHICLES")).isSelected());
        });
    }

    private static void key(Scene scene, KeyCode code, boolean control) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(type, "", "", code, false, control, false, false));
        finishTransitions(scene);
        layout(scene);
    }

    /** Focus needs a real window. */
    @Test void theKeyboardReachesEveryViewAndThePhases() throws Exception {
        Stage stage = on(() -> {
            var window = new Stage();
            window.setScene(scene(1010, 490));
            window.show();
            return window;
        });
        try {
            run(() -> {
                Scene scene = stage.getScene();
                press(scene, "roadEditorToggle", "applyRoadButton", "runButton", "playButton");
                panels(scene, false, true);
                assertFalse(node(scene, "analyticsStudio").isFocusTraversable(), "only the view inside scrolls");
                node(scene, "analytics-OVERVIEW").requestFocus();
                for (View view : List.of(View.PERFORMANCE, View.ALGORITHM, View.VEHICLES, View.EVENTS)) {
                    key(scene, KeyCode.RIGHT, false);
                    assertEquals("analytics-" + view, scene.getFocusOwner().getId());
                    for (View each : View.values()) {
                        Node shown = ((Pane) node(scene, "analyticsViews")).getChildren().get(1 + each.ordinal());
                        assertEquals(SCROLLS.get(each), shown.getId());
                        assertEquals(each == view, shown.isVisible());
                    }
                }

                press(scene, "analytics-ALGORITHM");
                node(scene, "analytics-EVENTS").requestFocus();
                key(scene, KeyCode.TAB, false);
                assertEquals("algorithmScroll", scene.getFocusOwner().getId());
                key(scene, KeyCode.TAB, false);
                assertEquals("explain-0", scene.getFocusOwner().getId());
                key(scene, KeyCode.RIGHT, false);
                assertEquals("explain-1", scene.getFocusOwner().getId(), "keeps the focus");
                assertExplains(scene, 1);

                key(scene, KeyCode.DIGIT2, true);
                assertEquals("analyticsToggle", scene.getFocusOwner().getId());
                for (String id : List.of("analytics-OVERVIEW", "algorithmScroll", "explain-1", "vehiclesNext"))
                    if (scene.lookup("#" + id) != null)
                        assertFalse(node(scene, id).isFocusTraversable(), id + " is closed");
            });
        } finally {
            run(stage::close);
        }
    }

    /** The last page is reached with the button that is then disabled, so the other one takes the focus. */
    @Test void pagingToTheEndKeepsTheKeyboardInPlace() throws Exception {
        Stage stage = on(() -> {
            var window = new Stage();
            window.setScene(scene(1280, 700));
            window.show();
            return window;
        });
        try {
            run(() -> {
                Scene scene = stage.getScene();
                press(scene, "roadEditorToggle", "applyRoadButton", "runButton", "restartButton");
                panels(scene, false, true);
                press(scene, "analytics-VEHICLES");
                node(scene, "vehiclesNext").requestFocus();
                press(scene, "vehiclesNext", "vehiclesNext");
                assertEquals("vehiclesPrevious", scene.getFocusOwner().getId());
            });
        } finally {
            run(stage::close);
        }
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1440,900", "1536,793", "1010,490"})
    void everyViewFitsBesideAnyPanel(double width, double height) throws Exception {
        String size = (int) width + "x" + (int) height;
        Scene scene = on(() -> scene(width, height));
        Bounds[] empty = new Bounds[2];
        run(() -> {
            for (int controls = 0; controls < 2; controls++) {
                panels(scene, controls == 1, true);
                empty[controls] = bounds(scene, "analyticsStudio");
            }
            runSecondAdaptiveCycle(scene);
        });
        for (boolean controls : new boolean[] {false, true}) {
            run(() -> {
                panels(scene, controls, true);
                Bounds before = empty[controls ? 1 : 0];
                Bounds drawer = bounds(scene, "analyticsStudio");
                assertEquals(before.getWidth(), drawer.getWidth(), 0.5, "the drawer keeps its size");
                assertEquals(before.getHeight(), drawer.getHeight(), 0.5);
            });
            for (View view : View.values())
                run(() -> {
                    press(scene, "analytics-" + view);
                    assertFits(scene, view, view.name().toLowerCase(Locale.ROOT) + "-" + size
                            + (controls ? "-both" : "-analytics"));
                });
        }
    }

    @Test void sixAndTwoPhasesFitTheSmallestStudio() throws Exception {
        RoadLayout noLefts = RoadPreset.STANDARD_URBAN.layout();
        for (Approach arm : Approach.values())
            noLefts = noLefts.withLaneUse(arm, 0, noLefts.arm(arm).inbound().getFirst().without(Turn.LEFT));
        var two = ScenarioDraft.of(noLefts).build();
        var six = ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withScheme(PhaseScheme.CUSTOM)
                .withCustomPhases(6).withPhase(new Movement(Approach.EAST, Turn.LEFT), 4)
                .withPhase(new Movement(Approach.SOUTH, Turn.LEFT), 5).build();
        run(() -> {
            Scene scene = scene(1010, 490);
            panels(scene, true, true);
            for (var scenario : List.of(six, two)) { // the last of six phases is gone afterwards
                int phases = scenario.phases().size();
                demo(scene).run(scenario);
                layout(scene);
                press(scene, "analytics-OVERVIEW");
                assertEquals(phases, node(scene, "greenRows").lookupAll(".green-row").stream()
                        .filter(Node::isVisible).count());
                assertFits(scene, View.OVERVIEW, "overview-1010x490-both-" + phases + "-phases");
                press(scene, "analytics-ALGORITHM");
                assertExplains(scene, 0);
                assertNull(scene.lookup("#explain-" + phases));
                press(scene, "explain-" + (phases - 1));
                assertExplains(scene, phases - 1);
                assertFits(scene, View.ALGORITHM, "algorithm-1010x490-both-" + phases + "-phases");
            }
        });
    }

    /** Nothing is cut off, nothing needs scrolling sideways, and the end of the view can be reached. */
    private static void assertFits(Scene scene, View view, String name) throws Exception {
        ScrollPane scroll = scroll(scene, view);
        scroll.setVvalue(0);
        layout(scene);
        save(scene, name);
        Bounds drawer = bounds(scene, "analyticsStudio");
        Bounds area = scroll.localToScene(scroll.getLayoutBounds());
        assertTrue(area.getMinY() >= drawer.getMinY() && area.getMaxY() <= drawer.getMaxY() + 0.5
                && area.getMaxX() <= drawer.getMaxX() + 0.5, name);
        assertTrue(area.getHeight() > 50, name + " leaves " + area.getHeight());
        assertTrue(bounds(scene, "analyticsTabs").getMaxX() <= bounds(scene, "analyticsTime").getMinX()
                && bounds(scene, "analyticsTime").getMaxX() <= drawer.getMaxX() + 0.5, name + " header");
        Bounds content = scroll.getContent().getLayoutBounds();
        assertTrue(content.getWidth() <= scroll.getViewportBounds().getWidth() + 0.5, name + " needs "
                + content.getWidth() + " of " + scroll.getViewportBounds().getWidth());
        boolean overflows = content.getHeight() > scroll.getViewportBounds().getHeight() + 0.5;
        assertEquals(overflows, scroll.isFocusTraversable(), name);
        for (Node card : ((Pane) scroll.getContent()).getChildren()) assertHoldsItsContent(card, name);
        for (Node found : node(scene, "analyticsViews").lookupAll("*"))
            if (found instanceof Labeled label && onScreen(label) && label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText(), name);

        if (!overflows) return;
        scroll.setVvalue(1);
        layout(scene);
        save(scene, name + "-end");
        Bounds end = scroll.getContent().localToScene(scroll.getContent().getLayoutBounds());
        assertEquals(area.getMaxY(), end.getMaxY(), 1, name + " can be scrolled to its end");
        scroll.setVvalue(0);
    }

    private static void assertHoldsItsContent(Node card, String name) {
        Bounds box = card.localToScene(card.getLayoutBounds());
        for (Node found : card.lookupAll("*")) {
            if (found == card || !(found instanceof Labeled) || !onScreen(found)) continue;
            Bounds inside = found.localToScene(found.getLayoutBounds());
            assertTrue(inside.getMaxX() <= box.getMaxX() + 0.5 && inside.getMaxY() <= box.getMaxY() + 0.5,
                    name + ": " + ((Labeled) found).getText() + " leaves its card");
        }
    }
}
