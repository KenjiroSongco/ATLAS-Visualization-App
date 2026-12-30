package atlas.ui;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.value.ObservableNumberValue;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;

/** Connects the panel buttons to PanelState and shows each panel as the state says. */
public class DashboardController {
    /** Set while the keyboard is in use. atlas.css draws the focus ring only then. */
    private static final PseudoClass KEYBOARD = PseudoClass.getPseudoClass("keyboard");

    /** Green-time chart column widths: in the wide dock, and beside the Control Panel. */
    private static final double[] NAME_COLUMN = {85, 64};
    private static final double[] VALUE_COLUMN = {93, 55};

    private final PanelState panels = new PanelState();
    private final PanelTransition controlsTransition =
            new PanelTransition(panels.controlsOpenProperty());
    private final PanelTransition analyticsTransition =
            new PanelTransition(panels.analyticsOpenProperty());

    @FXML private Region dashboard;
    @FXML private ToggleButton controlsToggle;
    @FXML private ToggleButton analyticsToggle;
    @FXML private Region controlPanel;
    @FXML private ControlPanelController controlPanelController;
    @FXML private ScrollPane analyticsStudio;
    @FXML private ScrollPane statusSidebar;
    @FXML private StatusSidebarController statusSidebarController;

    @FXML private void initialize() {
        connect(controlsToggle, panels.controlsOpenProperty(), "Controls");
        connect(analyticsToggle, panels.analyticsOpenProperty(), "Analytics");

        reveal(controlPanel, RevealPane.Edge.LEFT, controlsTransition,
                panels.controlsOpenProperty(), "control-drawer");
        reveal(analyticsStudio, RevealPane.Edge.BOTTOM, analyticsTransition,
                panels.analyticsOpenProperty(), "analytics-drawer");
        tightenChartBesideControlPanel();

        returnFocus(panels.controlsOpenProperty(), controlPanel, controlsToggle);
        returnFocus(panels.analyticsOpenProperty(), analyticsStudio, analyticsToggle);
        controlPanelController.reachableWhen(panels.controlsOpenProperty());
        controlPanelController.setOnHide(() -> {
            panels.controlsOpenProperty().set(false);
            controlsToggle.requestFocus();
        });

        panels.analyticsOpenProperty().addListener((property, was, open) -> {
            statusSidebarController.showCycleSummary(open);
            holdSidebarScrollBar(open);
        });
        analyticsTransition.progressProperty().addListener(
                (property, was, now) -> releaseSidebarScrollBar());

        dashboard.sceneProperty().addListener((property, was, scene) -> {
            if (scene != null) listenToKeyboard(scene);
        });
    }

    PanelState panels() {
        return panels;
    }

    PanelTransition controlsTransition() {
        return controlsTransition;
    }

    PanelTransition analyticsTransition() {
        return analyticsTransition;
    }

    private static void connect(ToggleButton toggle, BooleanProperty open, String name) {
        toggle.selectedProperty().bindBidirectional(open);
        toggle.textProperty().bind(
                Bindings.when(open).then("−   " + name).otherwise("+   " + name));
    }

    /**
     * A panel is there while it is open or still moving. Once closed it takes no space and cannot
     * be reached with Tab.
     */
    private static void reveal(Region panel, RevealPane.Edge edge, PanelTransition transition,
            BooleanProperty open, String styleClass) {
        RevealPane reveal = RevealPane.around(panel, edge, transition.progressProperty());
        reveal.getStyleClass().add(styleClass);
        var present = open.or(transition.progressProperty().greaterThan(0));
        for (Node node : new Node[] {reveal, panel}) {
            node.visibleProperty().bind(present);
            node.managedProperty().bind(present);
        }
    }

    /** The dock is narrower beside the Control Panel, and Figma tightens its chart there. */
    private void tightenChartBesideControlPanel() {
        var chart = (Parent) analyticsStudio.getContent();
        var progress = controlsTransition.progressProperty();
        for (Node name : chart.lookupAll(".green-name"))
            ((Region) name).minWidthProperty().bind(between(NAME_COLUMN, progress));
        for (Node value : chart.lookupAll(".green-value"))
            ((Region) value).minWidthProperty().bind(between(VALUE_COLUMN, progress));
    }

    private static DoubleBinding between(double[] widths, ObservableNumberValue progress) {
        return Bindings.createDoubleBinding(
                () -> widths[0] + (widths[1] - widths[0]) * progress.doubleValue(), progress);
    }

    /**
     * The cards swap at once but the sidebar's height takes 250ms to follow, which would flash a
     * scroll bar in and out. While it moves, the bar is set to what the final height will need.
     */
    private void holdSidebarScrollBar(boolean analyticsOpen) {
        var dock = (RevealPane) analyticsStudio.getParent();
        var column = (Region) dock.getParent();
        double finalHeight = column.getHeight() - (analyticsOpen ? dock.fullLength() : 0);
        boolean overflows = ((Region) statusSidebar.getContent()).prefHeight(-1) > finalHeight;
        statusSidebar.setVbarPolicy(
                overflows ? ScrollPane.ScrollBarPolicy.ALWAYS : ScrollPane.ScrollBarPolicy.NEVER);
        releaseSidebarScrollBar(); // already there if it was turned round before moving
    }

    private void releaseSidebarScrollBar() {
        double destination = panels.analyticsOpenProperty().get() ? 1 : 0;
        if (analyticsTransition.progressProperty().get() == destination)
            statusSidebar.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    }

    /** Closing a panel that holds the focus hands it back to the panel's button. */
    private static void returnFocus(BooleanProperty open, Node panel, Node toggle) {
        open.addListener((property, was, now) -> {
            if (!now && panel.getScene() != null && isInside(panel.getScene().getFocusOwner(), panel))
                toggle.requestFocus();
        });
    }

    private static boolean isInside(Node node, Node ancestor) {
        for (Node at = node; at != null; at = at.getParent())
            if (at == ancestor) return true;
        return false;
    }

    private void listenToKeyboard(Scene scene) {
        shortcut(scene, KeyCode.DIGIT1, panels.controlsOpenProperty());
        shortcut(scene, KeyCode.DIGIT2, panels.analyticsOpenProperty());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (!event.getCode().isModifierKey()) dashboard.pseudoClassStateChanged(KEYBOARD, true);
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED,
                event -> dashboard.pseudoClassStateChanged(KEYBOARD, false));
    }

    private static void shortcut(Scene scene, KeyCode digit, BooleanProperty open) {
        scene.getAccelerators().put(
                new KeyCodeCombination(digit, KeyCombination.CONTROL_DOWN),
                () -> open.set(!open.get()));
    }
}
