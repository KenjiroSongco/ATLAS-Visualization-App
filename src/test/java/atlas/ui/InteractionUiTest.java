package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Keyboard, focus and button states, on a window that is really shown. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class InteractionUiTest {
    private Stage stage;
    private Scene scene;

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    @BeforeEach void open() throws Exception {
        run(() -> {
            scene = scene(1200, 650);
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
    }

    @AfterEach void close() throws Exception {
        run(stage::close);
    }

    private void press(KeyCode code, boolean shift, boolean control) {
        Node target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene.getRoot();
        for (var type : java.util.List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
            Event.fireEvent(target, new KeyEvent(type, "", "", code, shift, control, false, false));
        finishTransitions(scene);
        layout(scene);
    }

    private void press(KeyCode code) {
        press(code, false, false);
    }

    private void click(String id) {
        fire(scene, id);
        finishTransitions(scene);
        layout(scene);
    }

    private void focus(String id) {
        node(scene, id).requestFocus();
    }

    private String focused() {
        return scene.getFocusOwner() == null ? null : scene.getFocusOwner().getId();
    }

    private boolean controlsOpen() {
        return controller(scene).panels().controlsOpenProperty().get();
    }

    private boolean analyticsOpen() {
        return controller(scene).panels().analyticsOpenProperty().get();
    }

    @Test void thePanelButtonsSayWhatTheyControl() throws Exception {
        run(() -> {
            assertEquals("Control Panel", node(scene, "controlsToggle").getAccessibleText());
            assertEquals("Analytics Studio", node(scene, "analyticsToggle").getAccessibleText());
            click("controlsToggle");
            assertEquals("Hide Control Panel", node(scene, "hideButton").getAccessibleText());
        });
    }

    @Test void ctrl1AndCtrl2ToggleThePanelsInEveryState() throws Exception {
        run(() -> {
            boolean controls = false;
            boolean analytics = false;
            // Visits all four states and leaves each of them by both shortcuts.
            for (KeyCode digit : new KeyCode[] {KeyCode.DIGIT1, KeyCode.DIGIT2, KeyCode.DIGIT1,
                    KeyCode.DIGIT2, KeyCode.DIGIT2, KeyCode.DIGIT1, KeyCode.DIGIT2, KeyCode.DIGIT1}) {
                press(digit, false, true);
                if (digit == KeyCode.DIGIT1) controls = !controls;
                else analytics = !analytics;
                assertEquals(controls, controlsOpen(), digit + " controls");
                assertEquals(analytics, analyticsOpen(), digit + " analytics");
                assertEquals(controls, node(scene, "controlPanel").isVisible());
                assertEquals(analytics, node(scene, "analyticsStudio").isVisible());
            }
            press(KeyCode.DIGIT1);
            assertFalse(controlsOpen(), "1 without Ctrl does nothing");
        });
    }

    @Test void tabAndShiftTabVisitOnlyTheUsableControls() throws Exception {
        run(() -> {
            focus("controlsToggle");
            press(KeyCode.TAB);
            assertEquals("analyticsToggle", focused());
            press(KeyCode.TAB);
            assertEquals("viewportHost", focused(), "the closed panel is skipped");
            press(KeyCode.TAB);
            assertEquals("playButton", focused(), "disabled buttons are skipped");
            press(KeyCode.TAB);
            assertEquals("roadLayouts", focused(), "disabled buttons are skipped");
            press(KeyCode.TAB);
            assertEquals("roadEditorToggle", focused());
            press(KeyCode.TAB);
            assertEquals("controlsToggle", focused());
            click("controlsToggle");
            focus("analyticsToggle");
            press(KeyCode.TAB);
            assertEquals("hideButton", focused());
            press(KeyCode.TAB);
            assertEquals("viewportHost", focused());
            press(KeyCode.TAB);
            assertEquals("playButton", focused());
            press(KeyCode.TAB);
            assertEquals("roadLayouts", focused());
            press(KeyCode.TAB, true, false);
            assertEquals("playButton", focused());
            press(KeyCode.TAB, true, false);
            assertEquals("viewportHost", focused());
            press(KeyCode.TAB, true, false);
            assertEquals("hideButton", focused());
            press(KeyCode.TAB, true, false);
            assertEquals("analyticsToggle", focused());
        });
    }

    @Test void spaceActivatesTheFocusedControlOnce() throws Exception {
        run(() -> {
            focus("controlsToggle");
            press(KeyCode.SPACE);
            assertTrue(controlsOpen());
            assertEquals("controlsToggle", focused(), "opening keeps focus on the toggle");
            press(KeyCode.SPACE);
            assertFalse(controlsOpen());
            focus("analyticsToggle");
            press(KeyCode.SPACE);
            assertTrue(analyticsOpen());
            assertEquals("analyticsToggle", focused());
        });
    }

    @Test void hideReturnsFocusToControls() throws Exception {
        run(() -> {
            click("controlsToggle");
            focus("hideButton");
            press(KeyCode.SPACE);
            assertFalse(controlsOpen());
            assertEquals("controlsToggle", focused());
        });
    }

    @Test void closingAPanelThatHoldsTheFocusReturnsItToTheToggle() throws Exception {
        run(() -> {
            click("controlsToggle");
            focus("hideButton");
            press(KeyCode.DIGIT1, false, true);
            assertEquals("controlsToggle", focused());

            click("analyticsToggle");
            Node inside = scene.getRoot().lookup("#northBar");
            inside.setFocusTraversable(true); // Analytics Studio has no control of its own yet
            inside.requestFocus();
            press(KeyCode.DIGIT2, false, true);
            assertEquals("analyticsToggle", focused());
        });
    }

    @Test void changingTheOtherPanelLeavesTheFocusAlone() throws Exception {
        run(() -> {
            click("controlsToggle");
            focus("hideButton");
            press(KeyCode.DIGIT2, false, true);
            assertEquals("hideButton", focused());
            press(KeyCode.DIGIT2, false, true);
            assertEquals("hideButton", focused());
        });
    }

    @Test void aPanelThatIsClosingCannotBeTabbedInto() throws Exception {
        run(() -> {
            click("controlsToggle");
            fire(scene, "controlsToggle");
            hold(scene, controller(scene).controlsTransition(), 125);
            assertTrue(node(scene, "controlPanel").isVisible(), "still on screen");
            focus("analyticsToggle");
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(
                    KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            assertEquals("viewportHost", focused());
        });
    }

    private boolean keyboardMode() {
        return scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("keyboard"));
    }

    private void mousePress() {
        Event.fireEvent(scene.getRoot(), new MouseEvent(MouseEvent.MOUSE_PRESSED, 500, 300, 500, 300,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false,
                false, null));
    }

    @Test void theFocusRingIsForKeyboardUseOnly() throws Exception {
        run(() -> {
            assertFalse(keyboardMode(), "no ring at start");
            press(KeyCode.TAB);
            assertTrue(keyboardMode());
            mousePress();
            assertFalse(keyboardMode());
            press(KeyCode.CONTROL);
            assertFalse(keyboardMode(), "a modifier alone is not navigation");
            press(KeyCode.DIGIT1, false, true);
            assertTrue(keyboardMode());
        });
    }

    private void state(Node node, String name, boolean on) {
        node.pseudoClassStateChanged(PseudoClass.getPseudoClass(name), on);
        layout(scene);
    }

    @Test void theFocusRingIsBlueSeparatedAndMovesNothing() throws Exception {
        run(() -> {
            click("controlsToggle");
            press(KeyCode.TAB);
            for (String id : new String[] {"controlsToggle", "analyticsToggle", "hideButton"}) {
                var control = (Region) node(scene, id);
                var before = bounds(scene, id);
                state(control, "focused", true);
                assertNotNull(control.getBorder(), id);
                var stroke = control.getBorder().getStrokes().get(0);
                assertEquals(Color.web("#1F5FBF"), stroke.getTopStroke(), id);
                assertEquals(2, stroke.getWidths().getTop(), id);
                assertEquals(-4, stroke.getInsets().getTop(), id + " leaves a 2px gap");
                assertEquals(before, bounds(scene, id), id + " keeps its size");
                state(control, "focused", false);
                assertTrue(control.getBorder() == null || control.getBorder().getStrokes().isEmpty());
            }
            mousePress();
            var toggle = (Region) node(scene, "analyticsToggle");
            state(toggle, "focused", true);
            assertTrue(toggle.getBorder() == null || toggle.getBorder().getStrokes().isEmpty(),
                    "no ring after the mouse");
        });
    }

    private Paint fill(String id) {
        var fills = ((Region) node(scene, id)).getBackground().getFills();
        return fills.get(fills.size() - 1).getFill();
    }

    private void assertStates(String id, String rest, String hover, String pressed) {
        Node node = node(scene, id);
        layout(scene);
        assertEquals(Color.web(rest), fill(id), id + " at rest");
        state(node, "hover", true);
        assertEquals(Color.web(hover), fill(id), id + " hover");
        state(node, "armed", true);
        assertEquals(Color.web(pressed), fill(id), id + " pressed");
        state(node, "armed", false);
        state(node, "hover", false);
    }

    @Test void enabledButtonsReactToHoverAndPress() throws Exception {
        run(() -> {
            assertStates("roadLayouts", "#EFEFEF", "#E4E4E4", "#D7D7D7");
            assertStates("controlsToggle", "#EFEFEF", "#E4E4E4", "#D7D7D7");
            click("controlsToggle");
            assertStates("controlsToggle", "#1C1C1C", "#333333", "#000000");
            assertStates("hideButton", "#EFEFEF", "#E4E4E4", "#D7D7D7");
            assertStates("playButton", "#1C1C1C", "#333333", "#000000");
        });
    }

    @Test void disabledButtonsDoNotReactToTheMouse() throws Exception {
        run(() -> {
            assertStates("restartButton", "#EFEFEF", "#EFEFEF", "#EFEFEF");
            click("controlsToggle");
            assertStates("applyButton", "#C9C9C9", "#C9C9C9", "#C9C9C9");
        });
    }
}
