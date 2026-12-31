package atlas.simulation;

import atlas.road.Approach;
import atlas.road.RoadLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * How much traffic a scenario has and when it arrives. The numbers are chosen, not measured. The same
 * demand always leads to the same vehicles on the same road, see {@link DemandSchedule}.
 *
 * @param arms one for every approach. Unmodifiable.
 * @param seed decides everything that is left to chance
 */
public record Demand(Map<Approach, ArmDemand> arms, Surge surge, long seed) {
    public static final long MAX_SEED = 999_999;

    private static final double SECONDS_PER_HOUR = 3600;

    /** Something to start from: more traffic from north and south, and a surge in the middle. */
    public static final Demand USUAL = new Demand(Map.of(
            Approach.NORTH, new ArmDemand(8, 400, 600, Map.of()),
            Approach.EAST, new ArmDemand(5, 300, 400, Map.of()),
            Approach.SOUTH, new ArmDemand(8, 400, 600, Map.of()),
            Approach.WEST, new ArmDemand(5, 300, 400, Map.of())), new Surge(40, 70, 50), 56);

    /** @throws IllegalArgumentException if an arm is missing or the seed is out of its range */
    public Demand {
        Map<Approach, ArmDemand> copy = new EnumMap<>(Approach.class);
        copy.putAll(arms);
        for (Approach approach : Approach.values())
            if (copy.get(approach) == null) throw new IllegalArgumentException("No demand for " + approach);
        arms = Collections.unmodifiableMap(copy);
        if (surge == null) throw new IllegalArgumentException("Missing surge");
        ArmDemand.requireRange(seed, MAX_SEED, "The seed");
    }

    public ArmDemand arm(Approach approach) {
        return arms.get(approach);
    }

    public Demand withArm(Approach approach, UnaryOperator<ArmDemand> change) {
        Map<Approach, ArmDemand> changed = new EnumMap<>(arms);
        changed.put(approach, change.apply(arm(approach)));
        return new Demand(changed, surge, seed);
    }

    public Demand withSurge(Surge surge) {
        return new Demand(arms, surge, seed);
    }

    public Demand withSeed(long seed) {
        return new Demand(arms, surge, seed);
    }

    /** Vehicles per second that arrive on an arm. After the planned end the last rate goes on. */
    double rate(Approach approach, double seconds) {
        ArmDemand arm = arm(approach);
        double part = Math.min(1, seconds / Surge.LATEST);
        return (arm.startRate() + (arm.endRate() - arm.startRate()) * part) / SECONDS_PER_HOUR
                * surge.factor(seconds);
    }

    /** At least as much as {@link #rate} at any time. */
    double highestRate(Approach approach) {
        ArmDemand arm = arm(approach);
        return Math.max(arm.startRate(), arm.endRate()) / SECONDS_PER_HOUR * surge.peakFactor();
    }

    /** What has to change before this traffic can use a road, for display. */
    List<String> problems(RoadLayout road) {
        List<String> problems = new ArrayList<>();
        arms.forEach((approach, arm) -> problems.addAll(arm.problems(road, approach)));
        problems.addAll(surge.problems());
        return problems;
    }
}
