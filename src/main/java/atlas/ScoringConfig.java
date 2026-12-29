package atlas;

/**
 * Settings of the experimental D03 scoring model, kept apart from TimingConfig.
 * referenceSpeed is in km/h; alpha is the speed sensitivity, where 0 means queue-only scoring.
 */
public record ScoringConfig(double referenceSpeed, double alpha) {
    public static final ScoringConfig DEFAULT = new ScoringConfig(40, 0.5);

    public ScoringConfig {
        if (!Double.isFinite(referenceSpeed) || referenceSpeed <= 0)
            throw new IllegalArgumentException(
                    "referenceSpeed must be finite and greater than 0, got " + referenceSpeed);
        if (!Double.isFinite(alpha) || alpha < 0 || alpha > 1)
            throw new IllegalArgumentException("alpha must be from 0 to 1, got " + alpha);
        alpha += 0.0; // turns -0.0 into 0.0
    }
}
