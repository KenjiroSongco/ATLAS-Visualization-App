package atlas.ui;

import java.util.function.LongConsumer;
import javafx.animation.AnimationTimer;

/**
 * Reports, once per frame while it runs, how many nanoseconds have passed since the last frame. Time
 * during which it is stopped is never reported.
 */
final class PlaybackClock extends AnimationTimer {
    private final LongConsumer onElapsed;
    private boolean running;
    private boolean hasLast;
    private long last;

    PlaybackClock(LongConsumer onElapsed) {
        this.onElapsed = onElapsed;
    }

    boolean isRunning() {
        return running;
    }

    void setRunning(boolean run) {
        if (run == running) return;
        running = run;
        hasLast = false;
        if (run) start();
        else stop();
    }

    /** The time comes from the system's monotonic clock, so changing the date does not matter. */
    @Override public void handle(long now) {
        long elapsed = hasLast ? now - last : 0;
        hasLast = true;
        last = now;
        if (elapsed > 0) onElapsed.accept(elapsed);
    }
}
