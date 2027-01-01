package atlas.evaluation;

import atlas.simulation.EvaluatedCycle;
import java.util.List;
import java.util.OptionalDouble;

/**
 * How often only queues counted because a speed was missing. The first cycle of an adaptive run always falls
 * back, as nothing has been measured before it.
 */
record Fallbacks(int cycles, int fallbacks) {
    static Fallbacks of(List<EvaluatedCycle> cycles) {
        return new Fallbacks(cycles.size(),
                (int) cycles.stream().filter(cycle -> !cycle.fallbackReasons().isEmpty()).count());
    }

    static Fallbacks afterTheFirst(List<EvaluatedCycle> cycles) {
        return of(cycles.stream().skip(1).toList());
    }

    /** From 0 to 1, or empty without any cycle. */
    OptionalDouble rate() {
        return cycles == 0 ? OptionalDouble.empty() : OptionalDouble.of((double) fallbacks / cycles);
    }
}
