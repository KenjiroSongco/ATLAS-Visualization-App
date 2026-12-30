package atlas.ui;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;

/** Connects the panel buttons to PanelState and shows each panel as the state says. */
public class DashboardController {
    private final PanelState panels = new PanelState();

    @FXML private ToggleButton controlsToggle;
    @FXML private ToggleButton analyticsToggle;
    @FXML private Node controlPanel;
    @FXML private ControlPanelController controlPanelController;
    @FXML private Node analyticsStudio;
    @FXML private StatusSidebarController statusSidebarController;

    @FXML private void initialize() {
        connect(controlsToggle, panels.controlsOpenProperty(), "Controls");
        connect(analyticsToggle, panels.analyticsOpenProperty(), "Analytics");
        show(controlPanel, panels.controlsOpenProperty());
        show(analyticsStudio, panels.analyticsOpenProperty());
        controlPanelController.setOnHide(() -> panels.controlsOpenProperty().set(false));

        panels.analyticsOpenProperty().addListener(
                (property, was, open) -> statusSidebarController.showCycleSummary(open));
        // The dock is narrower beside the Control Panel, and Figma tightens its chart there.
        panels.controlsOpenProperty().addListener((property, was, open) -> {
            if (open) analyticsStudio.getStyleClass().add("narrow");
            else analyticsStudio.getStyleClass().remove("narrow");
        });
    }

    PanelState panels() {
        return panels;
    }

    private static void connect(ToggleButton toggle, BooleanProperty open, String name) {
        toggle.selectedProperty().bindBidirectional(open);
        toggle.textProperty().bind(
                Bindings.when(open).then("−   " + name).otherwise("+   " + name));
    }

    /** A closed panel takes no space and cannot be reached with Tab. */
    private static void show(Node panel, BooleanProperty open) {
        panel.visibleProperty().bind(open);
        panel.managedProperty().bind(open);
    }
}
