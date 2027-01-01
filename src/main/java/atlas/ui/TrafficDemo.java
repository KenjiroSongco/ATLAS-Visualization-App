package atlas.ui;

import atlas.simulation.AdvancedDemo;
import atlas.simulation.CycleMode;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.RoadScenario;
import atlas.simulation.T12Demo;

/**
 * Runs the traffic of the dashboard, which is T12 unless the advanced demonstration or an applied road is
 * chosen: carries out what the playback buttons ask for, lets time pass while it plays in a visible window,
 * and says when there is something new to show.
 */
final class TrafficDemo {
    /**
     * The most real time that one frame makes up for while cycles repeat. They never end, so after the
     * computer has slept there would otherwise be hours to simulate before the window reacts again.
     */
    static final long LONGEST_FRAME = 250_000_000;

    private DemoPlayback playback = T12Demo.playback();
    private boolean advanced;
    /** The applied road that is run, or null for a demonstration. */
    private RoadScenario scenario;
    /** For applied roads. The demonstrations have a single cycle. */
    private CycleMode mode = CycleMode.SINGLE;
    private final PlaybackClock clock = new PlaybackClock(this::frame);
    private Runnable onChange = () -> {};
    private boolean windowShowing;

    void setOnChange(Runnable action) {
        onChange = action;
    }

    /** Another one after each change of what is run. */
    DemoPlayback playback() {
        return playback;
    }

    boolean advanced() {
        return advanced;
    }

    /** The applied road that is run, or null for a demonstration. */
    RoadScenario scenario() {
        return scenario;
    }

    /** What applied roads do when a cycle ends. */
    CycleMode mode() {
        return mode;
    }

    /**
     * Changes to the start of the other demonstration, or from an applied road to a demonstration, which
     * waits for Play. The speed is kept.
     */
    void setAdvanced(boolean advanced) {
        if (advanced == this.advanced && scenario == null) return;
        this.advanced = advanced;
        scenario = null;
        use(advanced ? AdvancedDemo.playback() : T12Demo.playback());
        changed();
    }

    /** Plays a road from the start, or goes on with it if it is the one that is run already. */
    void run(RoadScenario scenario) {
        if (!scenario.equals(this.scenario)) {
            advanced = false;
            this.scenario = scenario;
            use(scenario.playback(mode));
        }
        playback.play();
        changed();
    }

    /**
     * Goes back to the start of the applied road in another mode, and waits for Play. The speed is kept.
     * Does nothing if the mode is the same or a demonstration is run.
     */
    void setMode(CycleMode mode) {
        if (mode == this.mode || scenario == null) return;
        this.mode = mode;
        use(scenario.playback(mode));
        changed();
    }

    private void use(DemoPlayback next) {
        while (next.speed() != playback.speed()) next.cycleSpeed();
        playback = next;
    }

    boolean clockRunning() {
        return clock.isRunning();
    }

    /** Closing or hiding the window pauses the traffic, which then waits for Play. */
    void setWindowShowing(boolean showing) {
        windowShowing = showing;
        if (!showing) pause();
        updateClock();
    }

    /** Does nothing unless it is playing. */
    void pause() {
        if (playback.state() != State.PLAYING) return;
        playback.pause();
        changed();
    }

    void togglePlay() {
        if (playback.state() == State.PLAYING) playback.pause();
        else playback.play();
        changed();
    }

    void restart() {
        playback.restart();
        changed();
    }

    void stepSecond() {
        playback.stepSecond();
        changed();
    }

    void nextPhase() {
        playback.nextPhase();
        changed();
    }

    void cycleSpeed() {
        playback.cycleSpeed();
        changed();
    }

    /** Lets the time since the last frame pass, but not all of a long gap while cycles repeat. */
    void frame(long nanos) {
        boolean repeats = scenario != null && mode != CycleMode.SINGLE;
        elapsed(repeats ? Math.min(nanos, LONGEST_FRAME) : nanos);
    }

    /** Lets exactly this much real time pass. */
    void elapsed(long nanos) {
        playback.advance(nanos);
        changed();
    }

    private void changed() {
        updateClock();
        onChange.run();
    }

    private void updateClock() {
        clock.setRunning(windowShowing && playback.state() == State.PLAYING);
    }
}
