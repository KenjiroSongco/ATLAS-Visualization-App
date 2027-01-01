package atlas.simulation;

import atlas.CyclePlan;
import atlas.road.IntersectionGeometry;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Plays one cycle of signals and traffic from start to end. In the other {@link CycleMode modes} it plays
 * cycle after cycle and is never complete. It has no clock of its own: whoever shows it reports how much
 * real time has passed.
 *
 * <p>Any time that has been reached can be shown again, by a {@link Replay} from the start. Everything here
 * belongs to one thread. Only the replay may be worked out on another.
 */
public final class DemoPlayback {
    public enum State { PAUSED, PLAYING, COMPLETE }

    private static final int FASTEST = 4;
    /** More than any cycle takes. Keeps a huge elapsed time from overflowing. */
    private static final long LONGEST_ADVANCE = 3600 * TrafficSimulation.NANOS_PER_SECOND;

    private final Supplier<? extends CycleRun> runs;

    private CycleRun run;
    private State state;
    private int speed = 1;
    /** The furthest that this run has got, however far back it is shown now. */
    private long recordedNanos;
    /** The only replay that may still be shown, or null. */
    private Replay pending;

    public DemoPlayback(IntersectionGeometry geometry, SignalProgram signals, long seed) {
        this(() -> new PlannedRun(geometry, signals, seed));
    }

    /** @param runs gives a new run at every start, and always the same one */
    DemoPlayback(Supplier<? extends CycleRun> runs) {
        this.runs = runs;
        rewind();
    }

    private void rewind() {
        dropReplay();
        run = runs.get();
        recordedNanos = 0;
        state = State.PAUSED;
    }

    private void dropReplay() {
        if (pending != null) pending.cancel();
        pending = null;
    }

    public State state() {
        return state;
    }

    /** How many simulated seconds pass per second: 1, 2 or 4. */
    public int speed() {
        return speed;
    }

    public long nanos() {
        return run.nanos();
    }

    /** The latest time reached since the run started. Going back to an earlier one does not change it. */
    public long recordedNanos() {
        return recordedNanos;
    }

    /** The time that has really passed in the simulation, including any overrun and all earlier cycles. */
    public double seconds() {
        return (double) run.nanos() / TrafficSimulation.NANOS_PER_SECOND;
    }

    /** The current cycle, counting from 0. */
    public int cycleIndex() {
        return run.cycleIndex();
    }

    /** The time that has really passed since the current cycle began, including any overrun. */
    public double cycleSeconds() {
        return (double) run.cycleNanos() / TrafficSimulation.NANOS_PER_SECOND;
    }

    /** How long the cycle before the current one took, if there was one. */
    public Optional<CompletedCycle> previousCycle() {
        return run.previousCycle();
    }

    /** What the current plan is based on. Only present in the adaptive mode. */
    public Optional<AdaptivePlan> adaptivePlan() {
        return run.adaptivePlan();
    }

    /** What has been measured in the current cycle so far, for the next plan. Empty for a single cycle. */
    public List<LaneCoverage> coverage() {
        return run.coverage();
    }

    /**
     * What the traffic has really done since the start, over all cycles. Present for applied roads in every
     * mode, and empty for the demonstrations. Immutable, and the same object until the next step ends.
     */
    public Optional<TrafficAnalytics> analytics() {
        return run.analytics();
    }

    /**
     * Some of the vehicles that have arrived but not finished, at the same time as {@link #analytics}.
     *
     * @param offset how many to skip. Beyond the last one, the page is empty.
     * @param limit from 0 to {@link UnfinishedPage#MOST_TRIPS}
     */
    public UnfinishedPage unfinished(int offset, int limit) {
        return run.unfinished(offset, limit);
    }

    /** The trips behind {@link TrafficAnalytics#sample}, oldest first. */
    public List<VehicleTrip> recentTrips() {
        return run.recentTrips();
    }

    /** The latest cycles, fallbacks and held clearances, oldest first. Empty for the demonstrations. */
    public List<RunEvent> events() {
        return run.events();
    }

    /** How the plan of the current cycle came about. Empty for the demonstrations. */
    public Optional<PlanExplanation> explanation() {
        return run.explanation();
    }

    /** The plan of the current cycle. */
    public CyclePlan plan() {
        return run.plan();
    }

    /** How far the plan has got. The same as cycleSeconds() until a clearance is held. */
    public double planSeconds() {
        return run.planSeconds();
    }

    /** How much longer than planned the clearance of each phase of this cycle has lasted so far. */
    public List<Double> overruns() {
        return run.overruns();
    }

    /** The sum of all overruns of this cycle so far. The plan's own cycle never includes it. */
    public double overrunSeconds() {
        return run.overruns().stream().mapToDouble(Double::doubleValue).sum();
    }

    /** Whether all signals stay red after the planned clearance, until the junction is clear. */
    public boolean holding() {
        return run.holding();
    }

    /** How long the clearance has been held for, or 0 if it is not. */
    public double holdSeconds() {
        return holding() ? overruns().get(plan().intervals().indexOf(signal().phase())) : 0;
    }

    public SignalStatus signal() {
        return run.signal();
    }

    public List<Vehicle> vehicles() {
        return run.vehicles();
    }

    /** How many vehicles have arrived but found no room on the simulated road yet. */
    public int waitingOutside() {
        return run.waitingOutside();
    }

    /** Starts or continues. Once complete, starts again from the beginning. */
    public void play() {
        dropReplay();
        if (state == State.COMPLETE) rewind();
        state = State.PLAYING;
    }

    public void pause() {
        if (state == State.PLAYING) state = State.PAUSED;
    }

    /** Goes back to the beginning and waits there. The speed is kept. */
    public void restart() {
        rewind();
    }

    /**
     * Pauses and begins to go to a time that has been reached before. Nothing else changes until the replay
     * is {@link #commit committed}. A later request, or anything else that moves the playback or starts it,
     * cancels the replay.
     *
     * @param targetNanos from 0 to {@link #recordedNanos}
     * @throws IllegalArgumentException if that time has not been reached. Nothing changes then.
     */
    public Replay prepareReplay(long targetNanos) {
        if (targetNanos < 0 || targetNanos > recordedNanos)
            throw new IllegalArgumentException(
                    "Cannot go to " + targetNanos + " ns, as only 0 to " + recordedNanos + " ns are recorded");
        pause();
        dropReplay();
        pending = new Replay(runs, targetNanos);
        return pending;
    }

    /**
     * Shows a replay that is ready, paused or complete. The speed and what is recorded are kept.
     *
     * @return false if it is not ready or no longer wanted. Nothing changes then.
     */
    public boolean commit(Replay replay) {
        if (replay != pending || !replay.ready()) return false;
        pending = null;
        run = replay.run();
        state = run.complete() ? State.COMPLETE : State.PAUSED;
        return true;
    }

    /** Moves on by the real time that has passed, times the speed. Does nothing unless playing. */
    public void advance(long elapsedNanos) {
        if (state != State.PLAYING || elapsedNanos <= 0) return;
        run.advanceTo(run.nanos() + Math.min(elapsedNanos, LONGEST_ADVANCE) * speed);
        moved();
    }

    /** Pauses and moves on by one simulated second. */
    public void stepSecond() {
        pause();
        run.advanceTo(run.nanos() + TrafficSimulation.NANOS_PER_SECOND);
        moved();
    }

    /** Pauses and moves on to the next green, or to the end of a single cycle after the last one. */
    public void nextPhase() {
        pause();
        run.advanceToNextPhase();
        moved();
    }

    public void cycleSpeed() {
        speed = speed == FASTEST ? 1 : speed * 2;
    }

    private void moved() {
        dropReplay();
        recordedNanos = Math.max(recordedNanos, run.nanos());
        if (run.complete()) state = State.COMPLETE;
    }
}
