package atlas.ui;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.simulation.CycleMode;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.T12Demo;
import atlas.ui.viewport.TrafficPainter;
import atlas.ui.viewport.ViewportPane;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

/**
 * Passes the playback buttons and the choice of the cycle mode on to the traffic, and shows where in the
 * cycle it is, or the workspace tools instead.
 */
public class PlaybackBarController {
    /** On the row of buttons while it also has the cycle modes. atlas.css then makes room for them. */
    private static final String WITH_CYCLES = "with-cycles";
    /** On the track while it has the slider of the workspace, which draws its own. */
    private static final String WITH_HISTORY = "with-history";

    private final CycleTimeline timeline = new CycleTimeline();
    private TrafficDemo demo;
    private String mode;
    /** What to call each phase in the note, or null to leave the note as it is. */
    private List<String> phaseNames;
    /** Whether one cycle follows the other. */
    private boolean repeats;
    private CyclePlan plan;
    /** Null while there is no choice of the cycle mode. */
    private ChoiceButtons<CycleMode> modes;

    /** Both are loaded when the workspace is first switched on, and null before. */
    private WorkspaceToolsController tools;
    private Node toolsView;
    private Consumer<WorkspaceToolsController> connectTools;
    private Runnable onClean;
    private TrafficPainter road;

    @FXML private HBox playbackHeader;
    @FXML private CheckBox workspaceToggle;
    @FXML private Label timelineTitle;
    @FXML private Label noteLabel;
    @FXML private Label timeLabel;
    @FXML private Label modeLabel;
    @FXML private StackPane cycleTrack;
    @FXML private HBox playbackControls;
    @FXML private HBox cycleModes;
    @FXML private Button restartButton;
    @FXML private Button playButton;
    @FXML private Button stepButton;
    @FXML private Button nextPhaseButton;
    @FXML private Button speedButton;

    @FXML private void initialize() {
        noteLabel.setText("Press Play to run the " + T12Demo.NAME + " traffic demo.");
        cycleTrack.getChildren().add(timeline);
        // Moves into the wide gaps of the header, so that long notes keep their room.
        HBox.setMargin(workspaceToggle, new Insets(0, -23, 0, -62));
        workspaceToggle.setTooltip(new Tooltip("Replay, mark and follow the traffic (Ctrl+3)"));
        workspaceToggle.focusTraversableProperty().bind(workspaceToggle.selectedProperty());
        workspaceToggle.selectedProperty().addListener((property, was, on) -> showWorkspace(on));
    }

    private static String title(CycleMode mode) {
        return switch (mode) {
            case SINGLE -> "Single cycle";
            case FIXED -> "Fixed repeating";
            case ADAPTIVE -> "Adaptive";
        };
    }

    private static String spoken(CycleMode mode) {
        return title(mode) + ". " + switch (mode) {
            case SINGLE -> "Stops when the cycle ends.";
            case FIXED -> "Repeats the first plan while the traffic goes on.";
            case ADAPTIVE -> "Makes a new plan for every cycle from measured queues and speeds.";
        } + " Changing it goes back to the start.";
    }

    /**
     * @param host receives the clicks on the viewport
     * @param onClean called when the answer of {@link #cleanView} may have changed
     */
    void connect(TrafficDemo demo, ViewportPane viewport, Node host, Runnable onClean) {
        this.demo = demo;
        this.onClean = onClean;
        connectTools = tools -> tools.connect(demo, viewport, host, onClean);
    }

    /** @param road what the traffic on screen is drawn with, or null while there is none */
    void setRoad(TrafficPainter road) {
        this.road = road;
        if (tools != null) tools.use(workspaceToggle.isSelected() ? road : null);
    }

    /** Whether the status sidebar should make way for the traffic. */
    boolean cleanView() {
        return tools != null && workspaceToggle.isSelected() && tools.isClean();
    }

    /** For the keyboard shortcut. Does nothing while the card is not in use. */
    void toggleWorkspace() {
        if (!workspaceToggle.isDisabled()) workspaceToggle.fire();
    }

    /** The tools take the place of the title, the note and the timeline. Everything else stays where it is. */
    private void showWorkspace(boolean on) {
        if (on && tools == null) loadTools();
        Node focused = toolsView.getScene() == null ? null : toolsView.getScene().getFocusOwner();
        if (!on && (DashboardController.isInside(focused, toolsView)
                || DashboardController.isInside(focused, tools.historyRow()))) workspaceToggle.requestFocus();
        for (Node node : List.of(timelineTitle, noteLabel, timeline)) show(node, !on);
        for (Node node : List.of(toolsView, tools.historyRow())) show(node, on);
        cycleTrack.getStyleClass().remove(WITH_HISTORY);
        if (on) cycleTrack.getStyleClass().add(WITH_HISTORY);
        else if (demo.isSeeking()) demo.pause(); // nothing would show that it is on its way
        tools.use(on ? road : null);
        onClean.run();
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private void loadTools() {
        try {
            var loader = new FXMLLoader(AtlasApp.resource("workspace-tools.fxml"));
            toolsView = loader.load();
            tools = loader.getController();
        } catch (IOException e) {
            throw new UncheckedIOException("The workspace tools did not load", e);
        }
        connectTools.accept(tools);
        playbackHeader.getChildren().add(0, toolsView);
        cycleTrack.getChildren().add(tools.historyRow());
    }

    /**
     * Call whenever something else is run. Before the first one only Play is available.
     *
     * @param mode what is run, such as "T12 demo"
     * @param phaseNames what to call each phase in a note about the plan, or null for no such note
     * @param cycles what happens when a cycle ends, or null if there is no choice
     */
    void open(DemoPlayback playback, String mode, List<String> phaseNames, CycleMode cycles) {
        this.mode = mode;
        this.phaseNames = phaseNames;
        repeats = cycles != null && cycles != CycleMode.SINGLE;
        showModes(cycles);
        noteLabel.setText("Demo traffic is simulated, not measured.");
        for (Button button : new Button[] {restartButton, stepButton, nextPhaseButton, speedButton})
            button.setDisable(false);
        workspaceToggle.setDisable(false);
    }

    /**
     * The buttons exist only while there is a choice. They stay the same ones from run to run, so that the
     * one just chosen keeps the focus.
     */
    private void showModes(CycleMode cycles) {
        boolean choice = cycles != null;
        if (!choice) {
            cycleModes.getChildren().clear();
            modes = null;
        } else {
            if (modes == null)
                modes = new ChoiceButtons<>(cycleModes, "cycles", List.of(CycleMode.values()),
                        PlaybackBarController::title, PlaybackBarController::spoken, demo::setMode);
            modes.select(cycles);
        }
        cycleModes.setVisible(choice);
        cycleModes.setManaged(choice);
        playbackControls.getStyleClass().remove(WITH_CYCLES);
        if (choice) playbackControls.getStyleClass().add(WITH_CYCLES);
    }

    /**
     * The time is the real one of the current cycle, and its end grows with any overrun. The timeline is
     * always the plan's.
     */
    void show(DemoPlayback playback) {
        if (playback.plan() != plan) {
            plan = playback.plan();
            timeline.setPlan(plan);
        }
        timelineTitle.setText(repeats ? "Cycle " + (playback.cycleIndex() + 1) : "Cycle timeline");
        String total = String.format(Locale.ROOT, "%.2f", plan.cycleSeconds() + playback.overrunSeconds());
        // Rounded down only until the end, where both times are the same.
        String elapsed = playback.state() == State.COMPLETE ? total : time(nanos(playback.cycleSeconds()));
        timeLabel.setText(elapsed + "  /  " + total + " s");
        PhaseInterval phase = playback.signal().phase();
        int index = phase == null ? -1 : plan.intervals().indexOf(phase);
        timeline.show(playback.planSeconds(), index);
        if (phaseNames != null)
            noteLabel.setText(planNote(playback, index < 0 ? "Cycle complete" : phaseNames.get(index)));
        State state = playback.state();
        playButton.setText(switch (state) {
            case PAUSED -> "Play";
            case PLAYING -> "Pause";
            case COMPLETE -> "Play again";
        });
        modeLabel.setText(mode + "  /  " + switch (state) {
            case PAUSED -> "Paused";
            case PLAYING -> "Playing";
            case COMPLETE -> "Complete";
        });
        speedButton.setText("Speed   " + playback.speed() + "x");
        speedButton.setAccessibleText("Playback speed, " + playback.speed() + "x");
        if (workspaceToggle.isSelected()) tools.show();
    }

    /** The phase, how far the plan is, what has come on top of it and who found no room on the road. */
    private static String planNote(DemoPlayback playback, String phase) {
        int outside = playback.waitingOutside();
        return String.format(Locale.ROOT, "%s  /  Plan %s of %.2f s  /  Overrun %.2f s", phase,
                time(nanos(playback.planSeconds())), playback.plan().cycleSeconds(),
                playback.overrunSeconds()) + (outside == 0 ? "" : "  /  " + outside + " waiting outside");
    }

    private static long nanos(double seconds) {
        return Math.round(seconds * 1e9);
    }

    /** Seconds with two decimals. Rounded down, so that the end is not shown before it is reached. */
    static String time(long nanos) {
        return String.format(Locale.ROOT, "%d.%02d", nanos / 1_000_000_000, nanos / 10_000_000 % 100);
    }

    void focusPlay() {
        playButton.requestFocus();
    }

    @FXML private void restart() {
        demo.restart();
    }

    @FXML private void togglePlay() {
        demo.togglePlay();
    }

    @FXML private void stepSecond() {
        demo.stepSecond();
    }

    @FXML private void nextPhase() {
        demo.nextPhase();
    }

    @FXML private void cycleSpeed() {
        demo.cycleSpeed();
    }
}
