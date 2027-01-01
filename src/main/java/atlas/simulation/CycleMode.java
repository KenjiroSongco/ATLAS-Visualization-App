package atlas.simulation;

/** What a playback does when a cycle ends. */
public enum CycleMode {
    /** Stops. */
    SINGLE,
    /** Repeats the plan made from the queues at the very start, while the traffic goes on. */
    FIXED,
    /** Makes a new plan from what was measured, while the traffic goes on, see {@link AdaptivePlan}. */
    ADAPTIVE
}
