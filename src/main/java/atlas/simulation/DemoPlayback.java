package atlas.simulation;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.road.IntersectionGeometry;
import java.util.List;

/**
 * Plays one cycle of signals and traffic from start to end, without repeating it. It has no clock of its
 * own: whoever shows it reports how much real time has passed.
 */
public final class DemoPlayback {
    public enum State { PAUSED, PLAYING, COMPLETE }

    private static final int FASTEST = 4;

    private final IntersectionGeometry geometry;
    private final SignalProgram signals;
    private final long seed;
    /** Whole nanoseconds, so that equal times are equal however many frames led to them. */
    private final long cycleNanos;

    private TrafficSimulation traffic;
    private long nanos;
    private State state = State.PAUSED;
    private int speed = 1;

    public DemoPlayback(IntersectionGeometry geometry, SignalProgram signals, long seed) {
        this.geometry = geometry;
        this.signals = signals;
        this.seed = seed;
        cycleNanos = nanos(signals.plan().cycleSeconds());
        rewind();
    }

    private static long nanos(double seconds) {
        return (long) Math.ceil(seconds * TrafficSimulation.NANOS_PER_SECOND);
    }

    private void rewind() {
        traffic = new TrafficSimulation(geometry, signals, seed);
        nanos = 0;
        state = State.PAUSED;
    }

    public State state() {
        return state;
    }

    /** How many simulated seconds pass per second: 1, 2 or 4. */
    public int speed() {
        return speed;
    }

    public long nanos() {
        return nanos;
    }

    public double seconds() {
        return (double) nanos / TrafficSimulation.NANOS_PER_SECOND;
    }

    public CyclePlan plan() {
        return signals.plan();
    }

    public SignalStatus signal() {
        return state == State.COMPLETE ? SignalStatus.COMPLETE : signals.at(seconds());
    }

    public List<Vehicle> vehicles() {
        return traffic.vehicles();
    }

    /** Starts or continues. Once complete, starts again from the beginning. */
    public void play() {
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

    /** Moves on by the real time that has passed, times the speed. Does nothing unless playing. */
    public void advance(long elapsedNanos) {
        if (state != State.PLAYING || elapsedNanos <= 0) return;
        moveTo(nanos + Math.min(elapsedNanos, cycleNanos) * speed);
    }

    /** Pauses and moves on by one simulated second. */
    public void stepSecond() {
        pause();
        moveTo(nanos + TrafficSimulation.NANOS_PER_SECOND);
    }

    /** Pauses and moves on to the next green, or to the end of the cycle after the last one. */
    public void nextPhase() {
        pause();
        for (PhaseInterval phase : plan().intervals()) {
            long start = nanos(phase.greenStart());
            if (start > nanos) {
                moveTo(start);
                return;
            }
        }
        moveTo(cycleNanos);
    }

    public void cycleSpeed() {
        speed = speed == FASTEST ? 1 : speed * 2;
    }

    private void moveTo(long target) {
        nanos = Math.min(target, cycleNanos);
        traffic.advanceTo(nanos);
        if (nanos == cycleNanos) state = State.COMPLETE;
    }
}
