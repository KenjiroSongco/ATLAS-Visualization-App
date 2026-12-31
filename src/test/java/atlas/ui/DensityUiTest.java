package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import atlas.ui.WindowPolicy.Density;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The dashboard at every target window size, and while it is resized. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class DensityUiTest {
    private static final Path SHOTS = Path.of("target", "ui-screenshots", "checkpoint5");
    private static final List<String> SCROLL_AREAS =
            List.of("controlPanel", "statusSidebar", "analyticsStudio");

    @BeforeAll static void start() throws Exception {
        Files.createDirectories(SHOTS);
        Fx.start();
    }

    private static Scene open(double width, double height, boolean controls, boolean analytics)
            throws Exception {
        Scene scene = scene(width, height);
        show(scene, controls, analytics);
        return scene;
    }

    private static void show(Scene scene, boolean controls, boolean analytics) {
        controller(scene).panels().controlsOpenProperty().set(controls);
        controller(scene).panels().analyticsOpenProperty().set(analytics);
        finishTransitions(scene);
        layout(scene);
    }

    private static boolean onScreen(Node node) {
        for (Node at = node; at != null; at = at.getParent())
            if (!at.isVisible()) return false;
        return true;
    }

    private static boolean scrolls(Scene scene, String id, Orientation orientation) {
        if (!onScreen(node(scene, id))) return false;
        for (Node found : node(scene, id).lookupAll(".scroll-bar"))
            if (found instanceof ScrollBar bar && bar.getOrientation() == orientation)
                return bar.isVisible();
        return false;
    }

    /** The areas that show a scroll bar: C, S and A, with "a" for the dock scrolling sideways. */
    private static String scrolling(Scene scene) {
        return (scrolls(scene, "controlPanel", Orientation.VERTICAL) ? "C" : "")
                + (scrolls(scene, "statusSidebar", Orientation.VERTICAL) ? "S" : "")
                + (scrolls(scene, "analyticsStudio", Orientation.VERTICAL) ? "A" : "")
                + (scrolls(scene, "analyticsStudio", Orientation.HORIZONTAL) ? "a" : "");
    }

    private static void assertNoTextIsCutOff(Scene scene, String where) {
        for (Node found : scene.getRoot().lookupAll("*"))
            if (found instanceof Labeled label && onScreen(label)
                    && label.lookup(".text") instanceof Text shown)
                assertEquals(label.getText(), shown.getText(), where);
    }

    private static void assertInside(Bounds inner, Bounds outer, String what) {
        assertTrue(inner.getMinX() >= outer.getMinX() - 0.5 && inner.getMinY() >= outer.getMinY() - 0.5
                && inner.getMaxX() <= outer.getMaxX() + 0.5 && inner.getMaxY() <= outer.getMaxY() + 0.5,
                what + ": " + inner + " is not inside " + outer);
    }

    /** The main regions stay in the window and never cover each other. */
    private static void assertRegionsAreSeparate(Scene scene, String where) {
        var window = new javafx.geometry.BoundingBox(0, 0, scene.getWidth(), scene.getHeight());
        List<String> shown = new ArrayList<>(List.of("topBar", "viewportHost", "playbackCard"));
        for (String id : SCROLL_AREAS) if (onScreen(node(scene, id))) shown.add(id);
        for (String id : shown) assertInside(bounds(scene, id), window, where + " " + id);
        for (int i = 0; i < shown.size(); i++)
            for (int j = i + 1; j < shown.size(); j++) {
                Bounds a = bounds(scene, shown.get(i));
                Bounds b = bounds(scene, shown.get(j));
                boolean apart = a.getMaxX() <= b.getMinX() + 0.5 || b.getMaxX() <= a.getMinX() + 0.5
                        || a.getMaxY() <= b.getMinY() + 0.5 || b.getMaxY() <= a.getMinY() + 0.5;
                assertTrue(apart, where + ": " + shown.get(i) + " overlaps " + shown.get(j));
            }
        for (String id : List.of("controlsToggle", "analyticsToggle", "scenarioStatus", "roadLayouts",
                "roadEditorToggle"))
            assertInside(bounds(scene, id), bounds(scene, "topBar"), where + " " + id);
        for (String id : List.of("restartButton", "speedButton", "cycleTrack"))
            assertInside(bounds(scene, id), bounds(scene, "playbackCard"), where + " " + id);
    }

    private static void assertSize(String expected, Bounds actual, String what) {
        String[] size = expected.split("x");
        assertEquals(Double.parseDouble(size[0]), actual.getWidth(), 2, what + " width");
        assertEquals(Double.parseDouble(size[1]), actual.getHeight(), 2, what + " height");
    }

    private static void save(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var copy = new BufferedImage((int) image.getWidth(), (int) image.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < copy.getHeight(); y++)
            for (int x = 0; x < copy.getWidth(); x++)
                copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        ImageIO.write(copy, "png", SHOTS.resolve(name).toFile());
    }

    /**
     * Viewport sizes for closed, Controls, Analytics and both; then the dock alone and beside the
     * Control Panel; then what scrolls in each state ("-" for nothing).
     */
    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({
        "1920,1000, 1516x712,1192x712,1516x476,1192x476, 1856x218,1532x218, -,-,-,-",
        "1440,900,  1036x612,712x612,1036x376,712x376,   1376x218,1052x218, -,-,-,-",
        "1400,900,  996x612,672x612,996x376,672x376,     1336x218,1012x218, -,-,-,-",
        "1399,900,  1083x696,807x696,1083x524,807x524,   1367x160,1091x160, -,-,-,-",
        "1440,899,  1124x695,848x695,1124x523,848x523,   1408x160,1132x160, -,-,-,-",
        "1536,793,  1220x589,944x589,1220x417,944x417,   1504x160,1228x160, -,-,-,-",
        "1536,784,  1220x580,944x580,1220x408,944x408,   1504x160,1228x160, -,-,-,-",
        "1366,688,  1050x484,774x484,1050x312,774x312,   1334x160,1058x160, -,-,-,-",
        "1280,640,  964x436,688x436,964x264,688x264,     1248x160,972x160,  -,-,-,-",
        "1000,640,  684x436,408x436,684x264,408x264,     968x160,692x160,   -,-,-,-",
        "1280,639,  1008x475,736x475,1008x327,736x327,   1256x140,984x140,  -,-,-,-",
        "999,640,   727x476,455x476,727x328,455x328,     975x140,703x140,   -,-,-,-",
        "1229,611,  957x447,685x447,957x299,685x299,     1205x140,933x140,  -,-,-,-",
        "1093,534,  821x370,549x370,821x222,549x222,     1069x140,797x140,  -,C,S,CS",
        "1024,496,  752x332,480x332,752x184,480x184,     1000x140,728x140,  S,CS,S,CS",
        "1008,488,  736x324,464x324,736x180,464x180,     984x136,712x136,   S,CS,S,CS",
        "911,432,   639x268,367x268,639x160,367x160,     887x100,615x100,   S,CS,SA,CSA",
        "853,400,   581x236,309x236,581x128,309x128,     829x100,557x100,   S,CS,SA,CSAa"})
    void everyTargetSizeFitsInAllFourStates(double width, double height,
            String closed, String controls, String analytics, String both,
            String dock, String dockBeside, String s0, String s1, String s2, String s3) throws Exception {
        String[] viewports = {closed, controls, analytics, both};
        String[] scrolls = {s0, s1, s2, s3};
        boolean guaranteed = width >= 1008 && height >= 488;
        run(() -> {
            Scene scene = scene(width, height);
            assertAll(java.util.stream.IntStream.range(0, 4).mapToObj(state -> () -> {
                boolean withControls = (state & 1) == 1;
                boolean withAnalytics = state >= 2;
                show(scene, withControls, withAnalytics);
                String where = (int) width + "x" + (int) height + " state " + state;
                save(scene, String.format("%04.0fx%04.0f-%s.png", width, height,
                        new String[] {"default", "controls", "analytics", "both"}[state]));
                Bounds viewport = bounds(scene, "viewportHost");
                assertSize(viewports[state], viewport, where + " viewport");
                if (withAnalytics) assertSize(withControls ? dockBeside : dock,
                        bounds(scene, "analyticsStudio"), where + " dock");
                assertEquals(scrolls[state].replace("-", ""), scrolling(scene), where + " scrolling");
                if (guaranteed) assertTrue(viewport.getWidth() >= 320 && viewport.getHeight() >= 180,
                        where + " viewport too small: " + viewport);
                assertRegionsAreSeparate(scene, where);
                assertNoTextIsCutOff(scene, where);
            }));
        });
    }

    @Test void everyControlPanelActionIsVisibleOnATypicalLaptop() throws Exception {
        run(() -> {
            Scene scene = open(1536, 793, true, false);
            for (String id : List.of("hideButton", "northQueue", "westSpeed", "applyButton", "resetButton"))
                assertInside(bounds(scene, id), bounds(scene, "controlPanel"), id);
            for (String id : List.of("activePhaseCard", "allocationCard", "scoringCard"))
                assertInside(bounds(scene, id), bounds(scene, "statusSidebar"), id);
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1536,793", "1280,640", "1024,496"})
    void theSystemFontStillFitsWhenInterIsMissing(double width, double height) throws Exception {
        run(() -> {
            Scene scene = sceneWithoutInter(width, height);
            for (int state = 0; state < 4; state++) {
                show(scene, (state & 1) == 1, state >= 2);
                save(scene, String.format("fallback-%04.0fx%04.0f-%d.png", width, height, state));
                for (Node found : scene.getRoot().lookupAll(".label"))
                    if (onScreen(found)) assertTrue(
                            ((Labeled) found).getFont().getName().startsWith("System"), "not the fallback");
                assertRegionsAreSeparate(scene, "state " + state);
                assertNoTextIsCutOff(scene, "state " + state);
            }
        });
    }

    /** Inter cannot be unloaded, so the stylesheet asks for families that do not exist instead. */
    private static Scene sceneWithoutInter(double width, double height) throws Exception {
        String css;
        try (var in = AtlasApp.resource("atlas.css").openStream()) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\"Inter", "\"Missing");
        }
        Scene scene = scene(width, height);
        scene.getRoot().getStylesheets().setAll("data:text/css;base64,"
                + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8)));
        layout(scene);
        return scene;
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
        assertEquals(width, scene.getRoot().getLayoutBounds().getWidth(), 0.5);
        assertEquals(height, scene.getRoot().getLayoutBounds().getHeight(), 0.5);
    }

    private static final double[][] SIZES = {{1440, 900}, {1280, 700}, {1008, 488}};
    private static final int[][] CROSSINGS = {{0, 1}, {1, 0}, {1, 2}, {2, 1}, {0, 2}, {2, 0}};

    private static void assertSameLayout(Scene expected, Scene actual, String what) {
        for (String id : List.of("topBar", "viewportHost", "controlPanel", "statusSidebar",
                "analyticsStudio", "activePhaseCard", "playbackCard", "controlsToggle"))
            if (onScreen(node(expected, id)))
                assertEquals(bounds(expected, id), bounds(actual, id), what + " " + id);
        assertEquals(scrolling(expected), scrolling(actual), what + " scrolling");
    }

    @Test void crossingAThresholdMidwayKeepsTheMovementAndEndsInTheRightLayout() throws Exception {
        run(() -> {
            for (int[] crossing : CROSSINGS)
                for (int panels = 1; panels < 4; panels++) {
                    double[] from = SIZES[crossing[0]];
                    double[] to = SIZES[crossing[1]];
                    boolean controls = (panels & 1) == 1;
                    boolean analytics = panels >= 2;
                    String what = (int) from[0] + " to " + (int) to[0] + " panels " + panels;
                    Scene scene = scene(from[0], from[1]);
                    var controller = controller(scene);
                    if (controls) fire(scene, "controlsToggle");
                    if (analytics) fire(scene, "analyticsToggle");
                    if (controls) hold(scene, controller.controlsTransition(), 125);
                    if (analytics) hold(scene, controller.analyticsTransition(), 125);

                    resize(scene, to[0], to[1]);
                    Scene settled = open(to[0], to[1], controls, analytics);
                    if (controls) {
                        assertEquals(0.5, controller.controlsTransition().progressProperty().get(), 0.01, what);
                        assertEquals(bounds(settled, "controlPanel").getWidth(),
                                bounds(scene, "controlPanel").getWidth(), 1, what + " full panel width");
                    }
                    if (analytics) {
                        assertEquals(0.5, controller.analyticsTransition().progressProperty().get(), 0.01, what);
                        assertEquals(bounds(settled, "analyticsStudio").getHeight(),
                                bounds(scene, "analyticsStudio").getHeight(), 1, what + " full dock height");
                        assertEquals(scrolls(settled, "statusSidebar", Orientation.VERTICAL),
                                scrolls(scene, "statusSidebar", Orientation.VERTICAL),
                                what + " sidebar bar already as it will end");
                    }
                    if (controls) controller.controlsTransition().animation().play();
                    if (analytics) controller.analyticsTransition().animation().play();
                    finishTransitions(scene);
                    layout(scene);
                    assertSameLayout(settled, scene, what);
                    assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED,
                            ((ScrollPane) node(scene, "statusSidebar")).getVbarPolicy(), what);
                }
        });
    }

    @Test void turningAPanelRoundAfterCrossingStillClosesIt() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            var transition = controller(scene).analyticsTransition();
            fire(scene, "analyticsToggle");
            hold(scene, transition, 125);
            resize(scene, 1280, 700);
            double reached = transition.progressProperty().get();
            fire(scene, "analyticsToggle");
            assertEquals(reached, transition.progressProperty().get(), 1e-9, "no jump");
            finishTransitions(scene);
            layout(scene);
            assertSameLayout(scene(1280, 700), scene, "closed again");
        });
    }

    /** Panels closed during the change get no CSS until shown, so their old sizes must not be used. */
    @Test void aPanelOpenedAfterCrossingUsesTheNewSizesAtOnce() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            resize(scene, 1008, 488);
            fire(scene, "analyticsToggle");
            hold(scene, controller(scene).analyticsTransition(), 25);
            assertEquals(136, bounds(scene, "analyticsStudio").getHeight(), 1);
            assertTrue(scrolls(scene, "statusSidebar", Orientation.VERTICAL));
        });
    }

    @Test void repeatedCrossingsLeaveNothingBehind() throws Exception {
        run(() -> {
            Scene scene = open(1440, 900, true, true);
            for (double[] size : new double[][] {{1280, 700}, {1008, 488}, {1440, 900}})
                resize(scene, size[0], size[1]); // lets scroll bar skins create their nodes once
            int nodes = scene.getRoot().lookupAll("*").size();
            var classes = List.copyOf(scene.getRoot().getStyleClass());
            for (int i = 0; i < 30; i++) {
                double[] size = SIZES[i % 3];
                resize(scene, size[0], size[1]);
                for (String name : List.of("compact", "constrained"))
                    assertTrue(scene.getRoot().getStyleClass().stream().filter(name::equals).count() <= 1);
            }
            resize(scene, 1440, 900);
            assertEquals(classes, scene.getRoot().getStyleClass());
            assertEquals(nodes, scene.getRoot().lookupAll("*").size());
            assertSameLayout(open(1440, 900, true, true), scene, "back to regular");
        });
    }

    @Test void theStyleClassesFollowTheSceneSize() throws Exception {
        run(() -> {
            Scene scene = scene(1440, 900);
            for (double[] size : SIZES) {
                resize(scene, size[0], size[1]);
                Density density = WindowPolicy.density(size[0], size[1]);
                var styles = scene.getRoot().getStyleClass();
                assertEquals(density.styleClasses().contains("compact"), styles.contains("compact"));
                assertEquals(density.styleClasses().contains("constrained"), styles.contains("constrained"));
            }
        });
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

    private static void press(Scene scene, KeyCode code, boolean control) {
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(),
                    new KeyEvent(type, "", "", code, false, control, false, false));
        finishTransitions(scene);
        layout(scene);
    }

    private static List<String> tabStops(Scene scene) {
        node(scene, "controlsToggle").requestFocus();
        List<String> stops = new ArrayList<>();
        do {
            stops.add(scene.getFocusOwner().getId());
            press(scene, KeyCode.TAB, false);
        } while (!stops.contains(scene.getFocusOwner().getId()) && stops.size() < 20);
        return stops;
    }

    @Test void focusStaysWhereItIsAcrossDensities() throws Exception {
        inWindow(1280, 700, scene -> {
            show(scene, true, true);
            for (String id : List.of("hideButton", "analyticsToggle")) {
                Node focused = node(scene, id);
                focused.requestFocus();
                for (double[] size : new double[][] {{1008, 488}, {1440, 900}, {1280, 700}}) {
                    resize(scene, size[0], size[1]);
                    assertSame(focused, scene.getFocusOwner(), id + " at " + size[0]);
                }
            }
        });
    }

    @Test void scrollAreasAreTabStopsOnlyWhileTheyOverflow() throws Exception {
        inWindow(1280, 700, scene -> {
            show(scene, true, true);
            assertEquals(List.of("controlsToggle", "analyticsToggle", "hideButton", "viewportHost",
                    "playButton", "roadLayouts", "roadEditorToggle"), tabStops(scene));
            resize(scene, 1008, 488);
            assertEquals(List.of("controlsToggle", "analyticsToggle", "controlPanel", "hideButton",
                    "viewportHost", "statusSidebar", "playButton", "roadLayouts", "roadEditorToggle"),
                    tabStops(scene));
            resize(scene, 853, 400);
            assertEquals(List.of("controlsToggle", "analyticsToggle", "controlPanel", "hideButton",
                    "viewportHost", "statusSidebar", "analyticsStudio", "playButton", "roadLayouts",
                    "roadEditorToggle"), tabStops(scene));
            resize(scene, 1280, 700);
            assertEquals(List.of("controlsToggle", "analyticsToggle", "hideButton", "viewportHost",
                    "playButton", "roadLayouts", "roadEditorToggle"), tabStops(scene));
        });
    }

    /** Where Tab or Shift+Tab leads from a node. Unlike press, leaves a held transition as it is. */
    private static String tabFrom(Scene scene, String id, boolean shift) {
        node(scene, id).requestFocus();
        assertEquals(id, scene.getFocusOwner().getId(), "starting point");
        for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(scene.getFocusOwner(),
                    new KeyEvent(type, "", "", KeyCode.TAB, shift, false, false, false));
        return scene.getFocusOwner().getId();
    }

    /** Halfway through the movement, on screen and with something to scroll to. */
    private static void assertHeldAndOverflowing(Scene scene, String id, PanelTransition transition) {
        assertEquals(125, transition.animation().getCurrentTime().toMillis(), 0.01, id + " held");
        assertEquals(0.5, transition.progressProperty().get(), 0.01, id + " halfway");
        assertTrue(onScreen(node(scene, id)), id + " still visible");
        assertTrue(scrolls(scene, id, Orientation.VERTICAL), id + " still overflows");
    }

    @Test void aClosingControlPanelThatOverflowsCannotBeTabbedInto() throws Exception {
        inWindow(1008, 488, scene -> {
            var transition = controller(scene).controlsTransition();
            show(scene, true, false);
            assertEquals("controlPanel", tabFrom(scene, "analyticsToggle", false), "while open");

            fire(scene, "controlsToggle");
            hold(scene, transition, 125);
            assertHeldAndOverflowing(scene, "controlPanel", transition);
            assertAll("closing",
                    () -> assertEquals("viewportHost", tabFrom(scene, "analyticsToggle", false), "Tab"),
                    () -> assertEquals("analyticsToggle", tabFrom(scene, "viewportHost", true), "Shift+Tab"));
            assertHeldAndOverflowing(scene, "controlPanel", transition);

            fire(scene, "controlsToggle");
            hold(scene, transition, 125);
            assertHeldAndOverflowing(scene, "controlPanel", transition);
            assertAll("turned round",
                    () -> assertEquals("controlPanel", tabFrom(scene, "analyticsToggle", false), "Tab"),
                    () -> assertEquals("controlPanel", tabFrom(scene, "hideButton", true), "Shift+Tab"));
        });
    }

    @Test void aClosingAnalyticsDockThatOverflowsCannotBeTabbedInto() throws Exception {
        inWindow(853, 400, scene -> {
            var transition = controller(scene).analyticsTransition();
            show(scene, false, true);
            assertEquals("analyticsStudio", tabFrom(scene, "statusSidebar", false), "while open");

            fire(scene, "analyticsToggle");
            hold(scene, transition, 125);
            assertHeldAndOverflowing(scene, "analyticsStudio", transition);
            // The dock lies between the sidebar and Play.
            assertAll("closing",
                    () -> assertEquals("playButton", tabFrom(scene, "statusSidebar", false), "Tab"),
                    () -> assertEquals("statusSidebar", tabFrom(scene, "playButton", true), "Shift+Tab"));
            assertHeldAndOverflowing(scene, "analyticsStudio", transition);

            fire(scene, "analyticsToggle");
            hold(scene, transition, 125);
            assertHeldAndOverflowing(scene, "analyticsStudio", transition);
            assertAll("turned round",
                    () -> assertEquals("analyticsStudio", tabFrom(scene, "statusSidebar", false), "Tab"),
                    () -> assertEquals("analyticsStudio", tabFrom(scene, "playButton", true), "Shift+Tab"));
        });
    }

    @Test void theKeyboardScrollsAFocusedAreaAndShowsItsRing() throws Exception {
        inWindow(1008, 488, scene -> {
            show(scene, true, false);
            for (String id : List.of("controlPanel", "statusSidebar")) {
                var area = (ScrollPane) node(scene, id);
                assertNotNull(area.getAccessibleText(), id + " has a name");
                Bounds before = bounds(scene, id);
                area.requestFocus();
                press(scene, KeyCode.DOWN, false);
                assertTrue(area.getVvalue() > 0, id + " scrolls with Down");
                double afterDown = area.getVvalue();
                press(scene, KeyCode.PAGE_DOWN, false);
                assertTrue(area.getVvalue() > afterDown, id + " scrolls with Page Down");
                press(scene, KeyCode.END, false);
                assertEquals(1, area.getVvalue(), 0.01, id + " reaches the end");
                area.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focused"), true);
                layout(scene);
                var stroke = area.getBorder().getStrokes().get(0);
                assertEquals(Color.web("#1F5FBF"), stroke.getTopStroke(), id);
                assertEquals(before, bounds(scene, id), id + " keeps its size");
            }
        });
    }

    @Test void closingThePanelStillReturnsFocusFromItsScrollArea() throws Exception {
        inWindow(1008, 488, scene -> {
            show(scene, true, false);
            node(scene, "controlPanel").requestFocus();
            press(scene, KeyCode.DIGIT1, true);
            assertEquals("controlsToggle", scene.getFocusOwner().getId());
            show(scene, true, false);
            node(scene, "hideButton").requestFocus();
            press(scene, KeyCode.SPACE, false);
            assertFalse(controller(scene).panels().controlsOpenProperty().get());
            assertEquals("controlsToggle", scene.getFocusOwner().getId());
        });
    }

    @Test void scrollBarsAreSlimAndKeepEveryInteractionState() throws Exception {
        run(() -> {
            Scene scene = open(1008, 488, true, false);
            ScrollBar bar = null;
            for (Node found : node(scene, "controlPanel").lookupAll(".scroll-bar"))
                if (found instanceof ScrollBar b && b.getOrientation() == Orientation.VERTICAL) bar = b;
            assertEquals(10, bar.getWidth(), 0.5);
            var thumb = (Region) bar.lookup(".thumb");
            assertTrue(thumb.getHeight() >= 24, "thumb is large enough to grab");
            assertEquals(Color.web("#8A8A8A"), fill(thumb));
            thumb.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), true);
            layout(scene);
            assertEquals(Color.web("#5F5F5F"), fill(thumb));
            thumb.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("pressed"), true);
            layout(scene);
            assertEquals(Color.web("#1C1C1C"), fill(thumb));
            for (String button : List.of(".increment-button", ".decrement-button"))
                assertEquals(0, ((Region) bar.lookup(button)).getHeight(), 0.5, button);
        });
    }

    private static javafx.scene.paint.Paint fill(Region region) {
        return region.getBackground().getFills().get(0).getFill();
    }
}
