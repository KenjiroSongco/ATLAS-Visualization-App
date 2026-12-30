package atlas.ui;

import javafx.fxml.FXML;

/** The scenario inputs are placeholders for now, so Hide is the panel's only action. */
public class ControlPanelController {
    private Runnable onHide = () -> {};

    void setOnHide(Runnable action) {
        onHide = action;
    }

    @FXML private void hide() {
        onHide.run();
    }
}
