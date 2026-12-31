package atlas.ui;

import atlas.PhaseInterval;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.T12Demo;
import java.util.List;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

/** Passes the playback buttons on to the demonstration and shows where in the cycle it is. */
public class PlaybackBarController {
    private final CycleTimeline timeline = new CycleTimeline();
    private TrafficDemo demo;
    private String mode;
    /** What to call each phase in the note, or null to leave the note as it is. */
    private List<String> phaseNames;

    @FXML private Label noteLabel;
    @FXML private Label timeLabel;
    @FXML private Label modeLabel;
    @FXML private StackPane cycleTrack;
    @FXML private Button restartButton;
    @FXML private Button playButton;
    @FXML private Button stepButton;
    @FXML private Button nextPhaseButton;
    @FXML private Button speedButton;

    @FXML private void initialize() {
        noteLabel.setText("Press Play to run the " + T12Demo.NAME + " traffic demo.");
        cycleTrack.getChildren().add(timeline);
    }

    void connect(TrafficDemo demo) {
        this.demo = demo;
    }

    /**
     * Call whenever something else is run. Before the first one only Play is available.
     *
     * @param mode what is run, such as "T12 demo"
     * @param phaseNames what to call each phase in a note about the plan, or null for no such note
     */
    void open(DemoPlayback playback, String mode, List<String> phaseNames) {
        this.mode = mode;
        this.phaseNames = phaseNames;
        noteLabel.setText("Demo traffic is simulated, not measured.");
        timeline.setPlan(playback.plan());
        for (Button button : new Button[] {restartButton, stepButton, nextPhaseButton, speedButton})
            button.setDisable(false);
    }

    /** The time is the real one, and its end grows with any overrun. The timeline is always the plan's. */
    void show(DemoPlayback playback) {
        String total = String.format(Locale.ROOT, "%.2f",
                playback.plan().cycleSeconds() + playback.overrunSeconds());
        // Rounded down only until the end, where both times are the same.
        String elapsed = playback.state() == State.COMPLETE ? total : time(playback.nanos());
        timeLabel.setText(elapsed + "  /  " + total + " s");
        PhaseInterval phase = playback.signal().phase();
        int index = phase == null ? -1 : playback.plan().intervals().indexOf(phase);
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
    }

    /** The phase, how far the plan is, what has come on top of it and who found no room on the road. */
    private static String planNote(DemoPlayback playback, String phase) {
        int outside = playback.waitingOutside();
        return String.format(Locale.ROOT, "%s  /  Plan %s of %.2f s  /  Overrun %.2f s", phase,
                time(Math.round(playback.planSeconds() * 1e9)), playback.plan().cycleSeconds(),
                playback.overrunSeconds()) + (outside == 0 ? "" : "  /  " + outside + " waiting outside");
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
