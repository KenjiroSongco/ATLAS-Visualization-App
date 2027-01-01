package atlas.simulation;

import atlas.CyclePlan;
import java.util.List;

/**
 * One cycle of an evaluation run.
 *
 * @param index counting from 0
 * @param elapsedSeconds more than 0. Less than planned if the run ended in this cycle, and more if clearances
 *     were held.
 * @param complete whether it came to its end before the run did
 * @param overruns how much longer than planned each phase's clearance lasted, in seconds. Unmodifiable.
 * @param fallbackReasons why only queues counted, or empty if the plan was made as intended. Unmodifiable.
 */
public record EvaluatedCycle(int index, double startSeconds, double elapsedSeconds, boolean complete,
        CyclePlan plan, List<Double> overruns, List<String> fallbackReasons) {
    public EvaluatedCycle {
        overruns = List.copyOf(overruns);
        fallbackReasons = List.copyOf(fallbackReasons);
    }
}
