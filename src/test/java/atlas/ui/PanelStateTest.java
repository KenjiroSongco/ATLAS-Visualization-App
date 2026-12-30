package atlas.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Plain objects only: the JavaFX toolkit is never started. */
class PanelStateTest {
    private final PanelState panels = new PanelState();

    private void assertState(boolean controls, boolean analytics) {
        assertEquals(controls, panels.controlsOpenProperty().get(), "controls");
        assertEquals(analytics, panels.analyticsOpenProperty().get(), "analytics");
    }

    private void setControls(boolean open) {
        panels.controlsOpenProperty().set(open);
    }

    private void setAnalytics(boolean open) {
        panels.analyticsOpenProperty().set(open);
    }

    @Test void bothPanelsStartClosed() {
        assertState(false, false);
    }

    @Test void eachPanelOpensAlone() {
        setControls(true);
        assertState(true, false);
        setControls(false);
        setAnalytics(true);
        assertState(false, true);
    }

    @Test void bothCanBeOpenedInEitherOrder() {
        setControls(true);
        setAnalytics(true);
        assertState(true, true);
        setControls(false);
        setAnalytics(false);
        setAnalytics(true);
        setControls(true);
        assertState(true, true);
    }

    @Test void closingOnePanelKeepsTheOther() {
        setControls(true);
        setAnalytics(true);
        setControls(false);
        assertState(false, true);
        setControls(true);
        setAnalytics(false);
        assertState(true, false);
    }

    @Test void repeatedChangesEndWhereTheLastOneLeftThem() {
        for (int i = 0; i < 25; i++) {
            setControls(i % 2 == 0);
            setAnalytics(i % 3 == 0);
        }
        assertState(true, true);
    }

    /** The controller relies on change notifications from the same property instances. */
    @Test void listenersHearOnlyTheirOwnPanel() {
        List<String> heard = new ArrayList<>();
        panels.controlsOpenProperty().addListener((p, was, is) -> heard.add("controls " + is));
        panels.analyticsOpenProperty().addListener((p, was, is) -> heard.add("analytics " + is));
        setControls(true);
        setControls(true);
        setAnalytics(true);
        setControls(false);
        assertEquals(List.of("controls true", "analytics true", "controls false"), heard);
    }
}
