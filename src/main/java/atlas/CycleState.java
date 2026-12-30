package atlas;

/**
 * The signal at one instant of a cycle. During clearance, phase is the one that just finished its
 * green. Elapsed and remaining seconds refer to the current green or clearance interval only.
 */
public record CycleState(int phaseIndex, PhaseInterval phase, SignalState signal,
                         double elapsedSeconds, double remainingSeconds) {
    public CycleState {
        if (phaseIndex < 0)
            throw new IllegalArgumentException("Negative phase index: " + phaseIndex);
        if (phase == null || signal == null)
            throw new IllegalArgumentException("Missing phase or signal");
        if (!Double.isFinite(elapsedSeconds) || elapsedSeconds < 0
                || !Double.isFinite(remainingSeconds) || remainingSeconds < 0)
            throw new IllegalArgumentException("Invalid elapsed or remaining time: "
                    + elapsedSeconds + ", " + remainingSeconds);
        elapsedSeconds += 0.0; // turns -0.0 into 0.0
        remainingSeconds += 0.0;
    }

    /** True only for the owning phase, and only while its signal is green. */
    public boolean isGreen(int index) {
        return signal == SignalState.GREEN && index == phaseIndex;
    }
}
