package atlas.ui;

import atlas.simulation.AdvancedDemo;
import atlas.simulation.CycleMode;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.Replay;
import atlas.simulation.RoadScenario;
import atlas.simulation.T12Demo;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javafx.application.Platform;

/**
 * Runs the traffic of the dashboard, which is T12 unless the advanced demonstration or an applied road is
 * chosen: carries out what the playback buttons ask for, lets time pass while it plays in a visible window,
 * goes back to recorded times, and says when there is something new to show.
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
    private int starts;

    /** Works out one replay at a time. Its thread ends when it has had nothing to do for a while. */
    private final ThreadPoolExecutor replays = new ThreadPoolExecutor(1, 1, 2, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), TrafficDemo::replayThread);
    private Consumer<Replay> replayer = TrafficDemo::finish;
    /** The replay that is being worked out, or null. */
    private Replay seeking;
    private boolean seekFailed;

    TrafficDemo() {
        replays.allowCoreThreadTimeOut(true);
    }

    private static Thread replayThread(Runnable work) {
        var thread = new Thread(work, "atlas-replay");
        thread.setDaemon(true);
        return thread;
    }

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

    /** Whether one cycle follows the other. */
    boolean repeats() {
        return scenario != null && mode != CycleMode.SINGLE;
    }

    /** Grows with every new start. Vehicles of different starts have nothing to do with each other. */
    int starts() {
        return starts;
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
        play();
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
        stopSeeking();
        while (next.speed() != playback.speed()) next.cycleSpeed();
        playback = next;
        starts++;
    }

    private void play() {
        stopSeeking();
        if (playback.state() == State.COMPLETE) starts++;
        playback.play();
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

    /** Also gives up going to another time. Does nothing if neither is happening. */
    void pause() {
        if (playback.state() != State.PLAYING && seeking == null) return;
        stopSeeking();
        playback.pause();
        changed();
    }

    void togglePlay() {
        if (playback.state() == State.PLAYING) playback.pause();
        else play();
        changed();
    }

    void restart() {
        stopSeeking();
        playback.restart();
        starts++;
        changed();
    }

    void stepSecond() {
        stopSeeking();
        playback.stepSecond();
        changed();
    }

    void nextPhase() {
        stopSeeking();
        playback.nextPhase();
        changed();
    }

    void cycleSpeed() {
        playback.cycleSpeed();
        changed();
    }

    /**
     * Pauses and goes to a recorded time, or the nearest one. The traffic on screen stays until the other
     * has been worked out, and for good if anything else is asked for before.
     */
    void seek(long nanos) {
        stopSeeking();
        long target = Math.clamp(nanos, 0L, playback.recordedNanos());
        playback.pause();
        if (target != playback.nanos()) {
            Replay replay = playback.prepareReplay(target);
            seeking = replay;
            replays.execute(() -> work(replay));
        }
        changed();
    }

    /** The time that it is on the way to, or that of the traffic on screen. */
    long targetNanos() {
        return seeking != null ? seeking.targetNanos() : playback.nanos();
    }

    boolean isSeeking() {
        return seeking != null;
    }

    /** Whether the last request for another time came to nothing. */
    boolean seekFailed() {
        return seekFailed;
    }

    /** Only for tests, which hold replays up or let them fail. Called on the thread of the replays. */
    void setReplayer(Consumer<Replay> replayer) {
        this.replayer = replayer;
    }

    static void finish(Replay replay) {
        while (replay.advance()) { } // it looks for a cancellation at every turn
    }

    private void work(Replay replay) {
        Throwable failure = null;
        try {
            replayer.accept(replay);
        } catch (Throwable problem) { // whatever it is, the window must not wait forever
            failure = problem;
        }
        Throwable result = failure;
        Platform.runLater(() -> arrived(replay, result));
    }

    private void arrived(Replay replay, Throwable failure) {
        if (replay != seeking) return;
        seeking = null;
        seekFailed = !playback.commit(replay);
        if (seekFailed)
            System.getLogger(TrafficDemo.class.getName()).log(System.Logger.Level.WARNING,
                    "The replay to " + replay.targetNanos() + " ns failed", failure);
        changed();
    }

    private void stopSeeking() {
        if (seeking != null) seeking.cancel();
        seeking = null;
        seekFailed = false;
    }

    /** Lets the time since the last frame pass, but not all of a long gap while cycles repeat. */
    void frame(long nanos) {
        elapsed(repeats() ? Math.min(nanos, LONGEST_FRAME) : nanos);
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
