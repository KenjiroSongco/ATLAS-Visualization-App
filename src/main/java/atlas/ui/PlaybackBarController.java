package atlas.ui;

import atlas.PhaseInterval;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.T12Demo;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

/** Passes the playback buttons on to the demonstration and shows where in the cycle it is. */
public class PlaybackBarController {
    private final CycleTimeline timeline = new CycleTimeline();
    private TrafficDemo demo;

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

    /** Call once, when the demonstration is first used. Until then only Play is available. */
    void open(DemoPlayback playback) {
        noteLabel.setText("Demo traffic is simulated, not measured.");
        timeline.setPlan(playback.plan());
        for (Button button : new Button[] {restartButton, stepButton, nextPhaseButton, speedButton})
            button.setDisable(false);
    }

    void show(DemoPlayback playback) {
        timeLabel.setText(time(playback.nanos()) + "  /  "
                + String.format(Locale.ROOT, "%.2f s", playback.plan().cycleSeconds()));
        PhaseInterval phase = playback.signal().phase();
        timeline.show(playback.seconds(), phase == null ? -1 : playback.plan().intervals().indexOf(phase));
        State state = playback.state();
        playButton.setText(switch (state) {
            case PAUSED -> "Play";
            case PLAYING -> "Pause";
            case COMPLETE -> "Play again";
        });
        modeLabel.setText(T12Demo.NAME + " demo  /  " + switch (state) {
            case PAUSED -> "Paused";
            case PLAYING -> "Playing";
            case COMPLETE -> "Complete";
        });
        speedButton.setText("Speed   " + playback.speed() + "x");
        speedButton.setAccessibleText("Playback speed, " + playback.speed() + "x");
    }

    /** Seconds with two decimals. Rounded down, so that the end is not shown before it is reached. */
    static String time(long nanos) {
        return String.format(Locale.ROOT, "%d.%02d", nanos / 1_000_000_000, nanos / 10_000_000 % 100);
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
