package atlas.ui;

import atlas.simulation.AdvancedDemo;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.T12Demo;

/**
 * Runs a demonstration for the dashboard, T12 unless the advanced one is chosen: carries out what the
 * playback buttons ask for, lets time pass while it plays in a visible window, and says when there is
 * something new to show.
 */
final class TrafficDemo {
    private DemoPlayback playback = T12Demo.playback();
    private boolean advanced;
    private final PlaybackClock clock = new PlaybackClock(this::elapsed);
    private Runnable onChange = () -> {};
    private boolean windowShowing;

    void setOnChange(Runnable action) {
        onChange = action;
    }

    /** Another one after each change between the demonstrations. */
    DemoPlayback playback() {
        return playback;
    }

    boolean advanced() {
        return advanced;
    }

    /** Changes to the start of the other demonstration, which waits for Play. The speed is kept. */
    void setAdvanced(boolean advanced) {
        if (advanced == this.advanced) return;
        this.advanced = advanced;
        int speed = playback.speed();
        playback = advanced ? AdvancedDemo.playback() : T12Demo.playback();
        while (playback.speed() != speed) playback.cycleSpeed();
        changed();
    }

    boolean clockRunning() {
        return clock.isRunning();
    }

    /** Closing or hiding the window pauses the demonstration, which then waits for Play. */
    void setWindowShowing(boolean showing) {
        windowShowing = showing;
        if (!showing && playback.state() == State.PLAYING) {
            playback.pause();
            changed();
        } else {
            updateClock();
        }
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

    /** Lets real time pass. Normally called by the clock. */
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
