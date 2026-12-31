package atlas.ui;

import atlas.road.StandardUrban;
import atlas.simulation.AdvancedDemo;
import atlas.simulation.DemoPlayback;
import atlas.simulation.T12Demo;
import atlas.ui.WindowPolicy.Density;
import atlas.ui.viewport.RoadPainter;
import atlas.ui.viewport.SceneryPainter;
import atlas.ui.viewport.TrafficPainter;
import atlas.ui.viewport.ViewportNavigation;
import atlas.ui.viewport.ViewportPane;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

/**
 * Connects the panel buttons to PanelState and fits the layout to the state and window size. Once Play
 * is pressed or the advanced demonstration is chosen, also shows the traffic in the viewport, sidebar
 * and playback card.
 */
public class DashboardController {
    /** Set while the keyboard is in use. atlas.css draws the focus ring only then. */
    private static final PseudoClass KEYBOARD = PseudoClass.getPseudoClass("keyboard");

    /** Green-time chart column widths: in the wide dock, and beside the Control Panel. */
    private static final double[] NAME_COLUMN = {85, 64};
    private static final double[] VALUE_COLUMN = {93, 55};
    /** The same columns below regular density, where they do not change. */
    private static final double[] SMALL_NAME_COLUMN = {52, 52};
    private static final double[] SMALL_VALUE_COLUMN = {40, 40};

    private final PanelState panels = new PanelState();
    private final PanelTransition controlsTransition =
            new PanelTransition(panels.controlsOpenProperty());
    private final PanelTransition analyticsTransition =
            new PanelTransition(panels.analyticsOpenProperty());
    private final ObjectProperty<Density> density = new SimpleObjectProperty<>(Density.REGULAR);
    private final ViewportPane viewport = new ViewportPane();
    private final TrafficDemo demo = new TrafficDemo();
    /** The demonstration on screen, or null while it is the static intersection. */
    private DemoPlayback shown;
    private ObservableValue<Boolean> windowShowing;

    @FXML private Region dashboard;
    @FXML private ToggleButton roadLayouts;
    @FXML private Label scenarioStatus;
    @FXML private ToggleButton controlsToggle;
    @FXML private ToggleButton analyticsToggle;
    @FXML private Region mainColumn;
    @FXML private StackPane viewportHost;
    @FXML private ScrollPane controlPanel;
    @FXML private ControlPanelController controlPanelController;
    @FXML private ScrollPane analyticsStudio;
    @FXML private ScrollPane statusSidebar;
    @FXML private StatusSidebarController statusSidebarController;
    @FXML private PlaybackBarController playbackCardController;

    @FXML private void initialize() {
        viewport.setPainter(SceneryPainter.over(
                new RoadPainter(StandardUrban.GEOMETRY), StandardUrban.GEOMETRY));
        viewportHost.getChildren().add(viewport);
        ViewportNavigation.install(viewportHost, viewport);

        connect(controlsToggle, panels.controlsOpenProperty(), "Controls");
        connect(analyticsToggle, panels.analyticsOpenProperty(), "Analytics");

        reveal(controlPanel, RevealPane.Edge.LEFT, controlsTransition,
                panels.controlsOpenProperty(), "control-drawer");
        reveal(analyticsStudio, RevealPane.Edge.BOTTOM, analyticsTransition,
                panels.analyticsOpenProperty(), "analytics-drawer");
        fitDockToWindow();
        sizeChartColumns();
        // A closing panel is still on screen, but Tab must already pass it by.
        controlPanel.focusTraversableProperty().bind(
                panels.controlsOpenProperty().and(overflowing(controlPanel)));
        analyticsStudio.focusTraversableProperty().bind(
                panels.analyticsOpenProperty().and(overflowing(analyticsStudio)));
        statusSidebar.focusTraversableProperty().bind(overflowing(statusSidebar));

        returnFocus(panels.controlsOpenProperty(), controlPanel, controlsToggle);
        returnFocus(panels.analyticsOpenProperty(), analyticsStudio, analyticsToggle);
        controlPanelController.reachableWhen(panels.controlsOpenProperty());
        controlPanelController.setOnHide(() -> {
            panels.controlsOpenProperty().set(false);
            controlsToggle.requestFocus();
        });

        panels.analyticsOpenProperty().addListener((property, was, open) -> {
            statusSidebarController.showCycleSummary(open);
            mainColumn.applyCss(); // hidden cards and panels keep old sizes until they are shown
            steadySidebarScrollBar();
        });
        analyticsTransition.progressProperty().addListener(
                (property, was, now) -> steadySidebarScrollBar());

        density.addListener((property, was, now) -> {
            dashboard.getStyleClass().removeAll(was.styleClasses());
            dashboard.getStyleClass().addAll(now.styleClasses());
        });
        dashboard.sceneProperty().addListener((property, was, scene) -> {
            if (scene == null) return;
            listenToKeyboard(scene);
            followSize(scene);
        });

        playbackCardController.connect(demo);
        demo.setOnChange(this::showDemo);
        roadLayouts.selectedProperty().addListener((property, was, advanced) -> demo.setAdvanced(advanced));
        windowShowing = dashboard.sceneProperty()
                .flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        windowShowing.addListener((property, was, showing) -> demo.setWindowShowing(showing));
    }

    /**
     * Replaces the static intersection, or the other demonstration, if this one is not open yet. The
     * camera and the panels stay as they are.
     */
    private void showDemo() {
        DemoPlayback playback = demo.playback();
        if (playback != shown) {
            shown = playback;
            boolean advanced = demo.advanced();
            scenarioStatus.setText(advanced ? AdvancedDemo.TITLE : T12Demo.TITLE);
            playbackCardController.open(playback, advanced);
            statusSidebarController.showPlan(playback.plan(), advanced);
            viewport.setPainter(new TrafficPainter(advanced ? AdvancedDemo.GEOMETRY : T12Demo.GEOMETRY,
                    playback::vehicles, playback::signal, advanced));
        }
        playbackCardController.show(playback);
        statusSidebarController.show(playback);
        viewport.repaint();
    }

    PanelState panels() {
        return panels;
    }

    TrafficDemo demo() {
        return demo;
    }

    ViewportPane viewport() {
        return viewport;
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

    /** Only style classes change with the window size. The panels and their movement carry on. */
    private void followSize(Scene scene) {
        Runnable update = () -> density.set(WindowPolicy.density(scene.getWidth(), scene.getHeight()));
        scene.widthProperty().addListener((property, was, now) -> update.run());
        scene.heightProperty().addListener((property, was, now) -> update.run());
        update.run();
    }

    private RevealPane dock() {
        return (RevealPane) analyticsStudio.getParent();
    }

    /** In a short window the dock shrinks and scrolls, so that the viewport stays usable. */
    private void fitDockToWindow() {
        dock().limitLength(gap -> WindowPolicy.dockLimit(mainColumn.getHeight(), gap));
        mainColumn.heightProperty().addListener((property, was, now) -> {
            dock().requestLayout();
            steadySidebarScrollBar();
        });
    }

    /** At regular density Figma tightens the chart's columns beside the Control Panel. */
    private void sizeChartColumns() {
        var chart = (Parent) analyticsStudio.getContent();
        for (Node name : chart.lookupAll(".green-name"))
            ((Region) name).minWidthProperty().bind(columnWidth(NAME_COLUMN, SMALL_NAME_COLUMN));
        for (Node value : chart.lookupAll(".green-value"))
            ((Region) value).minWidthProperty().bind(columnWidth(VALUE_COLUMN, SMALL_VALUE_COLUMN));
    }

    private DoubleBinding columnWidth(double[] regular, double[] small) {
        var progress = controlsTransition.progressProperty();
        return Bindings.createDoubleBinding(() -> {
            double[] widths = density.get() == Density.REGULAR ? regular : small;
            return widths[0] + (widths[1] - widths[0]) * progress.get();
        }, progress, density);
    }

    /** Tab reaches a scroll area only while there is something to scroll to with the keys. */
    private static BooleanBinding overflowing(ScrollPane area) {
        Node content = area.getContent();
        return Bindings.createBooleanBinding(
                () -> overflows(content.getLayoutBounds(), area),
                content.layoutBoundsProperty(), area.viewportBoundsProperty());
    }

    private static boolean overflows(Bounds content, ScrollPane area) {
        Bounds viewport = area.getViewportBounds();
        boolean scrollsSideways = area.getHbarPolicy() != ScrollPane.ScrollBarPolicy.NEVER;
        return content.getHeight() > viewport.getHeight() + 0.5
                || scrollsSideways && content.getWidth() > viewport.getWidth() + 0.5;
    }

    /**
     * The cards swap at once but the sidebar's height takes 250ms to follow, which would flash a
     * scroll bar in and out. While it moves, the bar is set to what the final height will need.
     */
    private void steadySidebarScrollBar() {
        boolean open = panels.analyticsOpenProperty().get();
        if (analyticsTransition.progressProperty().get() == (open ? 1 : 0)) {
            statusSidebar.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
            return;
        }
        double finalHeight = mainColumn.getHeight() - (open ? dock().fullLength() : 0);
        boolean overflows = statusSidebar.getContent().minHeight(-1) > finalHeight;
        statusSidebar.setVbarPolicy(
                overflows ? ScrollPane.ScrollBarPolicy.ALWAYS : ScrollPane.ScrollBarPolicy.NEVER);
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
