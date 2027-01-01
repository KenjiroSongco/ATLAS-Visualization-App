package atlas.ui;

import atlas.road.Point;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.RoadNames;
import atlas.simulation.Vehicle;
import atlas.ui.viewport.Camera;
import atlas.ui.viewport.TrafficPainter;
import atlas.ui.viewport.VehicleBox;
import atlas.ui.viewport.View;
import atlas.ui.viewport.ViewportPane;
import atlas.ui.viewport.WorkspaceOverlay;
import java.util.Comparator;
import java.util.List;
import javafx.fxml.FXML;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;

/**
 * The workspace tools in the playback card: going back to any recorded time, marks over the traffic, and
 * selecting and following a vehicle. They only look at the simulation and never change it.
 */
public class WorkspaceToolsController {
    private static final String HINT = "Click a vehicle to inspect it";
    private static final double SECOND = 1e9;
    private static final double PAGE_SECONDS = 10;
    /** How far beside a vehicle a click still selects it. */
    private static final double SLACK_PIXELS = 6;
    /** While following, unless the view is closer already. On wide roads it makes up for their scale. */
    private static final double FOLLOW_ZOOM = 2.5;
    private static final double KMH = 3.6;

    private final WorkspaceOverlay overlay = new WorkspaceOverlay();
    private TrafficDemo demo;
    private ViewportPane viewport;
    private Runnable onClean;
    /** What the traffic is drawn with, or null while the tools have nothing to work on. */
    private TrafficPainter road;
    /** The start that the selection belongs to. */
    private int starts;

    /** Whether the slider is held with the mouse. Nothing moves until it is let go. */
    private boolean scrubbing;
    /** Whether the slider is following the playback, and not the other way round. */
    private boolean updating;

    /** The ID of the selected vehicle, or null. */
    private Integer selected;
    /** What to say while none is selected. */
    private String hint = HINT;
    /** When the selected vehicle was found to be gone. Saying so is only true of that time. */
    private long goneNanos;

    @FXML private HBox workspaceTools;
    @FXML private HBox historyRow;
    @FXML private Slider historySlider;
    @FXML private Label historyLabel;
    @FXML private Button latestButton;
    @FXML private ToggleButton gridToggle;
    @FXML private ToggleButton slowToggle;
    @FXML private ToggleButton boundsToggle;
    @FXML private ToggleButton cleanToggle;
    @FXML private ToggleButton followToggle;
    @FXML private Label vehicleLabel;

    @FXML private void initialize() {
        historySlider.setBlockIncrement(1);
        historySlider.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            scrubbing = true;
            demo.pause();
        });
        historySlider.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (!scrubbing) return;
            scrubbing = false;
            demo.seek(chosenNanos());
        });
        historySlider.valueProperty().addListener((property, was, now) -> {
            if (updating) return;
            if (scrubbing) showTime();
            else demo.seek(chosenNanos());
        });
        historySlider.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            double page = switch (event.getCode()) {
                case PAGE_UP -> PAGE_SECONDS;
                case PAGE_DOWN -> -PAGE_SECONDS;
                default -> 0;
            };
            if (page == 0) return;
            historySlider.adjustValue(historySlider.getValue() + page);
            event.consume();
        });
        for (Node row : List.of(workspaceTools, historyRow))
            row.addEventHandler(KeyEvent.KEY_PRESSED, this::keyPressed);
    }

    /**
     * @param host receives the clicks on the viewport
     * @param onClean called when the clean view is switched on or off
     */
    void connect(TrafficDemo demo, ViewportPane viewport, Node host, Runnable onClean) {
        this.demo = demo;
        this.viewport = viewport;
        this.onClean = onClean;
        starts = demo.starts();
        overlay.setRoad(camera -> road.camera(camera));
        host.addEventHandler(MouseEvent.MOUSE_CLICKED, this::clicked);
        host.addEventHandler(KeyEvent.KEY_PRESSED, this::keyPressed);
        viewport.setOnTakeOver(() -> {
            followToggle.setSelected(false);
            show();
        });
    }

    HBox historyRow() {
        return historyRow;
    }

    /** Whether only the traffic and the playback card should be on screen. */
    boolean isClean() {
        return cleanToggle.isSelected();
    }

    /** @param road what the traffic is drawn with, or null while the workspace is off or other roads are shown */
    void use(TrafficPainter road) {
        if (road == this.road) return;
        this.road = road;
        scrubbing = false;
        deselect(HINT);
        show();
    }

    /** Call whenever something has changed, before the viewport is drawn. */
    void show() {
        if (demo.starts() != starts) {
            starts = demo.starts();
            scrubbing = false;
            deselect(HINT);
        }
        if (road == null) {
            viewport.setOverlay(null);
            viewport.stopTracking();
            return;
        }
        if (demo.playback().state() == State.PLAYING) scrubbing = false;
        showHistory();
        showVehicles();
    }

    // History

    private long chosenNanos() {
        return Math.round(historySlider.getValue() * SECOND);
    }

    private void showHistory() {
        long recorded = demo.playback().recordedNanos();
        historySlider.setDisable(recorded == 0);
        latestButton.setDisable(recorded == 0);
        updating = true;
        historySlider.setMax(recorded == 0 ? 1 : recorded / SECOND); // a slider without a length has no scale
        if (!scrubbing) historySlider.setValue(demo.targetNanos() / SECOND);
        updating = false;
        showTime();
    }

    private void showTime() {
        DemoPlayback playback = demo.playback();
        String end = " of " + PlaybackBarController.time(playback.recordedNanos()) + " s";
        if (scrubbing) historyLabel.setText("Go to " + PlaybackBarController.time(chosenNanos()) + end);
        else if (demo.isSeeking())
            historyLabel.setText("Replaying to " + PlaybackBarController.time(demo.targetNanos()) + end);
        else if (demo.seekFailed()) historyLabel.setText("Replay failed. Try again.");
        else historyLabel.setText("Run " + PlaybackBarController.time(playback.nanos()) + end
                    + (demo.repeats() ? ", cycle " + (playback.cycleIndex() + 1) : ""));
    }

    @FXML private void latest() {
        long recorded = demo.playback().recordedNanos();
        if (demo.targetNanos() != recorded) demo.seek(recorded);
    }

    // Marks and vehicles

    private void showVehicles() {
        boolean marks = !isClean();
        for (ToggleButton toggle : List.of(gridToggle, slowToggle, boundsToggle)) toggle.setDisable(!marks);
        List<Vehicle> vehicles = selected != null || marks && overlay.marksVehicles()
                ? demo.playback().vehicles() : List.of();
        long nanos = demo.playback().nanos();
        if (nanos != goneNanos) hint = HINT;
        Vehicle vehicle = null;
        if (selected != null) {
            vehicle = vehicles.stream().filter(each -> each.id() == selected).findFirst().orElse(null);
            if (vehicle == null) {
                deselect("Vehicle " + selected + " is not on the road now");
                goneNanos = nanos;
            }
        }
        vehicleLabel.setText(vehicle == null ? hint : describe(vehicle));
        overlay.show(vehicles, vehicle);
        viewport.setOverlay(marks && !overlay.isEmpty() ? overlay : null);
        if (vehicle != null && followToggle.isSelected()) track(vehicle);
        else viewport.stopTracking();
    }

    private static String describe(Vehicle vehicle) {
        return AnalyticsText.one(vehicle.type()) + " " + vehicle.id() + " from " + RoadNames.of(vehicle.approach())
                + ", " + AnalyticsText.decimal(vehicle.speed() * KMH, 1) + " km/h";
    }

    /** Keeps a vehicle in the middle of the viewport, which may be beyond where the view can be moved to. */
    private void track(Vehicle vehicle) {
        double zoom = Math.max(viewport.view().zoom(), Math.min(View.MAX_ZOOM, FOLLOW_ZOOM * road.reach()));
        viewport.track(zoom, new Point(vehicle.centre().x() / road.reach(), vehicle.centre().y() / road.reach()));
    }

    private void deselect(String hint) {
        selected = null;
        this.hint = hint;
        vehicleLabel.setText(hint);
        followToggle.setSelected(false);
    }

    private void select(Integer id) {
        if (id == null) deselect(HINT);
        selected = id;
        refresh();
    }

    private void refresh() {
        show();
        viewport.repaint();
    }

    @FXML private void mark() {
        overlay.setGrid(gridToggle.isSelected());
        overlay.setSlow(slowToggle.isSelected());
        overlay.setBounds(boundsToggle.isSelected());
        refresh();
    }

    @FXML private void clean() {
        onClean.run();
        refresh();
    }

    @FXML private void previous() {
        move(-1);
    }

    @FXML private void next() {
        move(1);
    }

    /** Goes through the vehicles in the order of their IDs, beginning with the one nearest to the junction. */
    private void move(int step) {
        List<Integer> ids = demo.playback().vehicles().stream().map(Vehicle::id).sorted().toList();
        int at = selected == null ? -1 : ids.indexOf(selected);
        select(at < 0 ? nearest() : ids.get(Math.floorMod(at + step, ids.size())));
    }

    /** Null on an empty road. */
    private Integer nearest() {
        return demo.playback().vehicles().stream()
                .min(Comparator.comparingDouble(vehicle -> Math.hypot(vehicle.centre().x(), vehicle.centre().y())))
                .map(Vehicle::id).orElse(null);
    }

    @FXML private void follow() {
        if (!followToggle.isSelected() || selected != null) refresh();
        else select(nearest());
    }

    /** A click beside all vehicles selects none. */
    private void clicked(MouseEvent event) {
        if (road == null || event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 1
                || !event.isStillSincePress() || viewport.getWidth() <= 0 || viewport.getHeight() <= 0) return;
        Point2D at = viewport.sceneToLocal(event.getSceneX(), event.getSceneY());
        Camera camera = road.camera(viewport.camera());
        select(VehicleBox.at(demo.playback().vehicles(), camera.toWorld(at.getX(), at.getY()),
                SLACK_PIXELS / camera.pixelsPerMetre()).map(Vehicle::id).orElse(null));
    }

    private void keyPressed(KeyEvent event) {
        if (event.getCode() != KeyCode.ESCAPE || selected == null) return;
        select(null);
        event.consume();
    }
}
