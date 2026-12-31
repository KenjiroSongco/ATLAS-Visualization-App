package atlas.ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

/** Which side panels are open. The two are independent, and both start closed. */
final class PanelState {
    private final BooleanProperty controlsOpen = new SimpleBooleanProperty(this, "controlsOpen");
    private final BooleanProperty analyticsOpen = new SimpleBooleanProperty(this, "analyticsOpen");

    BooleanProperty controlsOpenProperty() {
        return controlsOpen;
    }

    BooleanProperty analyticsOpenProperty() {
        return analyticsOpen;
    }
}
