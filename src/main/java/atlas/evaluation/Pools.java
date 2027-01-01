package atlas.evaluation;

import atlas.evaluation.Reduction.Status;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds up the waits of each controller over all seeds of a scenario, and over all scenarios. Every vehicle has
 * the same weight. There is no percentage if any of the runs in it has none.
 */
final class Pools {
    /** Stands for all scenarios. No scenario may have this name. */
    static final String ALL = "all";

    record Pool(String scenario, String controller, int runs, WaitSummary waits, Reduction reduction) {}

    private static final class Sum {
        int runs;
        WaitSummary waits = WaitSummary.NOTHING;
        /** Of the first run that cannot be compared, or null. */
        Status problem;

        void add(WaitSummary waits, Status status) {
            runs++;
            this.waits = this.waits.plus(waits);
            if (problem == null && status != Status.COMPUTED && status != Status.BASELINE) problem = status;
        }

        Reduction reduction(Sum fixed) {
            if (this == fixed) return Reduction.BASELINE;
            return problem == null ? Reduction.between(fixed.waits, waits, true) : Reduction.none(problem);
        }
    }

    private final String baseline;
    /** By scenario and then by controller, in the order in which they came. */
    private final Map<String, Map<String, Sum>> scenarios = new LinkedHashMap<>();
    private final Map<String, Sum> all = new LinkedHashMap<>();

    /** @param baseline the controller that the others are compared with */
    Pools(String baseline) {
        this.baseline = baseline;
    }

    void add(String scenario, String controller, WaitSummary waits, Reduction reduction) {
        scenarios.computeIfAbsent(scenario, name -> new LinkedHashMap<>())
                .computeIfAbsent(controller, id -> new Sum()).add(waits, reduction.status());
        all.computeIfAbsent(controller, id -> new Sum()).add(waits, reduction.status());
    }

    /** Scenario by scenario, and then all of them together. */
    List<Pool> pools() {
        List<Pool> pools = new ArrayList<>();
        scenarios.forEach((name, sums) -> addPools(pools, name, sums));
        addPools(pools, ALL, all);
        return pools;
    }

    private void addPools(List<Pool> pools, String scenario, Map<String, Sum> sums) {
        Sum fixed = sums.get(baseline);
        sums.forEach((controller, sum) ->
                pools.add(new Pool(scenario, controller, sum.runs, sum.waits, sum.reduction(fixed))));
    }
}
