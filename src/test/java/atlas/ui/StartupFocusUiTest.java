package atlas.ui;

import static atlas.ui.Fx.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Focus as the application really starts. Nothing here focuses a control by hand. */
@EnabledIfSystemProperty(named = "atlas.ui.tests", matches = "true",
        disabledReason = "graphical test; enable with -Datlas.ui.tests=true")
class StartupFocusUiTest {
    private Stage stage;
    private Scene scene;

    @BeforeAll static void start() throws Exception {
        Fx.start();
    }

    @BeforeEach void launch() throws Exception {
        run(() -> {
            stage = new Stage();
            new AtlasApp().start(stage);
            scene = stage.getScene();
        });
        drawFrames(); // JavaFX assigns initial focus on a frame, not in show()
    }

    @AfterEach void close() throws Exception {
        run(stage::close);
    }

    private void drawFrames() throws Exception {
        var frames = new AtomicInteger();
        Runnable count = frames::incrementAndGet;
        run(() -> scene.addPostLayoutPulseListener(count));
        await("two frames", () -> {
            Platform.requestNextPulse();
            return frames.get() >= 2;
        });
        run(() -> scene.removePostLayoutPulseListener(count));
    }

    private void press(KeyCode code, boolean shift, boolean control) throws Exception {
        run(() -> {
            Node target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene.getRoot();
            for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED))
                Event.fireEvent(target, new KeyEvent(type, "", "", code, shift, control, false, false));
        });
        drawFrames();
    }

    private void press(KeyCode code) throws Exception {
        press(code, false, false);
    }

    private Node focusOwner() throws Exception {
        return on(scene::getFocusOwner);
    }

    private String focused() throws Exception {
        return on(() -> scene.getFocusOwner().getId());
    }

    private boolean open(String toggle) throws Exception {
        return on(() -> ((ToggleButton) scene.lookup("#" + toggle)).isSelected());
    }

    private boolean ringOn(String id) throws Exception {
        return on(() -> {
            var control = (Region) scene.lookup("#" + id);
            // Windows may refuse a test window the foreground, so stand in for that part only.
            if (!stage.isFocused() && scene.getFocusOwner() == control)
                control.pseudoClassStateChanged(PseudoClass.getPseudoClass("focused"), true);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            return control.getBorder() != null && !control.getBorder().getStrokes().isEmpty();
        });
    }

    @Test void noButtonHasFocusAtLaunch() throws Exception {
        Node owner = focusOwner();
        assertFalse(owner instanceof ButtonBase, "focused without a ring: " + owner);
        assertFalse(ringOn("controlsToggle"));
        assertFalse(ringOn("analyticsToggle"));
    }

    @Test void tabVisitsTheRoadButtonsThenControlsThenAnalyticsAndShiftTabGoesBack() throws Exception {
        press(KeyCode.TAB);
        assertEquals("roadLayouts", focused());
        assertTrue(ringOn("roadLayouts"), "visibly focused");
        press(KeyCode.TAB);
        assertEquals("roadEditorToggle", focused());
        assertTrue(ringOn("roadEditorToggle"), "visibly focused");
        press(KeyCode.TAB);
        assertEquals("controlsToggle", focused());
        assertTrue(ringOn("controlsToggle"), "visibly focused");
        press(KeyCode.TAB);
        assertEquals("analyticsToggle", focused());
        assertTrue(ringOn("analyticsToggle"));
        press(KeyCode.TAB, true, false);
        assertEquals("controlsToggle", focused());
    }

    @Test void shiftTabFirstGoesToTheLastControl() throws Exception {
        press(KeyCode.TAB, true, false);
        assertEquals("playButton", focused());
        assertTrue(ringOn("playButton"));
        press(KeyCode.TAB, true, false);
        assertEquals("viewportHost", focused());
        assertTrue(ringOn("viewportHost"));
    }

    @Test void spaceBeforeNavigatingActivatesNothing() throws Exception {
        press(KeyCode.SPACE);
        assertFalse(open("controlsToggle"));
        assertFalse(open("analyticsToggle"));
        assertFalse(open("roadLayouts"));
        assertFalse(open("roadEditorToggle"));
        for (int i = 0; i < 3; i++) press(KeyCode.TAB);
        press(KeyCode.SPACE);
        assertTrue(open("controlsToggle"), "Space works once a toggle has focus");
    }

    @Test void shortcutsWorkBeforeAnythingHasFocus() throws Exception {
        press(KeyCode.DIGIT1, false, true);
        press(KeyCode.DIGIT2, false, true);
        assertTrue(open("controlsToggle"));
        assertTrue(open("analyticsToggle"));
        press(KeyCode.TAB);
        assertEquals("roadLayouts", focused(), "opening by shortcut leaves focus unclaimed");
    }

    @Test void comingBackToTheWindowKeepsTheFocus() throws Exception {
        for (int i = 0; i < 4; i++) press(KeyCode.TAB);
        Stage other = on(() -> {
            var window = new Stage();
            window.setWidth(200);
            window.setHeight(100);
            window.show();
            window.requestFocus();
            return window;
        });
        drawFrames();
        run(() -> {
            other.close();
            stage.requestFocus();
        });
        drawFrames();
        assertEquals("analyticsToggle", focused());
    }
}
