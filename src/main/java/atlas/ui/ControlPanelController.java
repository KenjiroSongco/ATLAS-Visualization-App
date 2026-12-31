package atlas.ui;

import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.control.Button;

/** The scenario inputs are placeholders for now, so Hide is the panel's only action. */
public class ControlPanelController {
    private Runnable onHide = () -> {};

    @FXML private Button hideButton;

    void setOnHide(Runnable action) {
        onHide = action;
    }

    /** Keeps Tab out of the panel while it is closing and still on screen. */
    void reachableWhen(ObservableValue<Boolean> open) {
        hideButton.focusTraversableProperty().bind(open);
    }

    @FXML private void hide() {
        onHide.run();
    }
}
