package atlas.evaluation;

import atlas.road.Approach;
import atlas.road.RoadPreset;
import atlas.simulation.ArmDemand;
import atlas.simulation.ControlPolicy;
import atlas.simulation.Demand;
import atlas.simulation.PhaseScheme;
import atlas.simulation.RoadScenario;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.Surge;
import atlas.simulation.VehiclePreset;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What to compare: every controller on every scenario with every seed. The road, its phases, the vehicles and
 * the turns are the same in all batches of this version.
 *
 * @param observationSeconds everyone arrives before this time
 * @param deadlineSeconds since the start of each run, by which everyone should have left
 * @param seeds of the traffic. Unmodifiable.
 * @param scenarios how much traffic there is. Unmodifiable.
 * @param controllers the fixed signals first, which the others are compared with. Unmodifiable.
 */
record EvaluationBatch(int observationSeconds, int deadlineSeconds, List<Integer> seeds, List<Scenario> scenarios,
        List<Controller> controllers) {
    static final int FORMAT_VERSION = 1;
    static final RoadPreset ROAD = RoadPreset.STANDARD_URBAN;
    static final PhaseScheme PHASES = PhaseScheme.SEQUENTIAL;
    static final VehiclePreset VEHICLES = VehiclePreset.CITY_STREETS;
    /** One that changes nothing. */
    static final Surge NO_SURGE = new Surge(0, 1, 0);

    static final int MAX_OBSERVATION = 3600;
    static final int MAX_DEADLINE = 7200;
    static final int MAX_RUNS = 500;

    /** Safe in every file and in spreadsheets, where some other first characters would start a formula. */
    private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");

    /** @param arms one for every approach */
    record Scenario(String name, Map<Approach, ArmDemand> arms, Surge surge) {
        Scenario {
            requireName(name);
            if (name.equals(Pools.ALL))
                throw new IllegalArgumentException("The name \"" + name + "\" is used for the pooled results");
            arms = Map.copyOf(arms);
        }
    }

    record Controller(String id, ControlPolicy policy) {
        Controller {
            requireName(id);
        }
    }

    /** @throws IllegalArgumentException if something cannot be used, saying what */
    EvaluationBatch {
        seeds = List.copyOf(seeds);
        scenarios = List.copyOf(scenarios);
        controllers = List.copyOf(controllers);
        require(observationSeconds >= 1 && observationSeconds <= MAX_OBSERVATION,
                "observationSeconds must be 1 to " + MAX_OBSERVATION + ": " + observationSeconds);
        require(deadlineSeconds >= observationSeconds && deadlineSeconds <= MAX_DEADLINE,
                "deadlineSeconds must be from observationSeconds (" + observationSeconds + ") to " + MAX_DEADLINE
                        + ": " + deadlineSeconds);
        require(!seeds.isEmpty(), "seeds must have at least one seed");
        require(!scenarios.isEmpty(), "scenarios must have at least one scenario");
        require(!controllers.isEmpty() && controllers.getFirst().policy().method() == ControlPolicy.Method.FIXED,
                "The first controller must be FIXED, as the others are compared with it");
        requireDifferent(seeds, "seed");
        requireDifferent(scenarios.stream().map(Scenario::name).toList(), "scenario");
        requireDifferent(controllers.stream().map(Controller::id).toList(), "controller");
        requireDifferent(controllers.stream().map(Controller::policy).toList(), "controller setting");
        long runs = (long) seeds.size() * scenarios.size() * controllers.size();
        require(runs <= MAX_RUNS, "The batch has " + runs + " runs, but at most " + MAX_RUNS + " are possible");
        for (Scenario scenario : scenarios) {
            for (int seed : seeds) demand(scenario, seed); // checks the seed
            List<String> problems = draft(scenario, seeds.getFirst()).check().problems();
            require(problems.isEmpty(), "Scenario " + scenario.name() + ": " + String.join(" ", problems));
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    private static void requireName(String name) {
        require(NAME.matcher(name).matches(), "\"" + name + "\" is not a possible name. Use 1 to 40 small letters,"
                + " digits and hyphens, and do not begin with a hyphen");
    }

    private static void requireDifferent(List<?> values, String what) {
        Set<Object> seen = new HashSet<>();
        for (Object value : values) require(seen.add(value), "There is more than one " + what + " " + value);
    }

    private static Demand demand(Scenario scenario, int seed) {
        return new Demand(scenario.arms(), scenario.surge(), seed);
    }

    private static ScenarioDraft draft(Scenario scenario, int seed) {
        return ScenarioDraft.of(ROAD.layout()).withScheme(PHASES).withVehicles(VEHICLES.mix())
                .withDemand(demand(scenario, seed));
    }

    static RoadScenario roadScenario(Scenario scenario, int seed) {
        return draft(scenario, seed).build();
    }

    int runs() {
        return seeds.size() * scenarios.size() * controllers.size();
    }
}
