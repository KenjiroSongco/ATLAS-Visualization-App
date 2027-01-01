package atlas.simulation;

import java.util.function.Supplier;

/**
 * A new run on its way from the start to a time that a {@link DemoPlayback} has reached before. As equal runs
 * are always the same, it ends up exactly as the playback was then.
 *
 * <p>One thread, which need not be the playback's, calls {@link #advance} until it returns false. The
 * playback's own thread then {@linkplain DemoPlayback#commit commits} it. Any thread may cancel it.
 */
public final class Replay {
    /** How much is simulated between two looks at whether it has been cancelled. */
    private static final long CHUNK = TrafficSimulation.NANOS_PER_SECOND;

    private final Supplier<? extends CycleRun> runs;
    private final long targetNanos;

    private CycleRun run;
    /** Set after the last change to the run, so that whoever sees it also sees all of the run. */
    private volatile boolean arrived;
    private volatile boolean cancelled;

    Replay(Supplier<? extends CycleRun> runs, long targetNanos) {
        this.runs = runs;
        this.targetNanos = targetNanos;
    }

    public long targetNanos() {
        return targetNanos;
    }

    /**
     * Simulates up to one more second. The first call also creates the traffic.
     *
     * @return whether there is more to do. False once it has arrived or been cancelled.
     */
    public boolean advance() {
        if (arrived || cancelled) return false;
        if (run == null) run = runs.get();
        run.advanceTo(Math.min(targetNanos, run.nanos() + CHUNK));
        if (run.nanos() == targetNanos) arrived = true;
        else if (run.complete())
            throw new IllegalStateException("The replay ended at " + run.nanos() + " ns, before " + targetNanos);
        return !arrived;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean cancelled() {
        return cancelled;
    }

    /** Whether it has arrived and has not been cancelled. */
    public boolean ready() {
        return arrived && !cancelled;
    }

    /** Only for the playback, once it is ready. */
    CycleRun run() {
        return run;
    }
}
