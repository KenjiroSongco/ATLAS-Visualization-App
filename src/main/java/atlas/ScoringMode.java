package atlas;

/** Which scoring behavior produced a set of traffic-mode scores. */
public enum ScoringMode {
    /** The D03 speed-deficit model, with a non-zero alpha. */
    SPEED_DEFICIT,
    /** P = Q because alpha is configured as 0. */
    CONFIGURED_QUEUE_ONLY,
    /** P = Q because data needed by D03 was unavailable, whatever alpha is. */
    QUEUE_ONLY_FALLBACK
}
