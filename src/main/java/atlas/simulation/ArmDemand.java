package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The traffic that arrives on one arm.
 *
 * @param queue how many vehicles wait at the start
 * @param startRate vehicles per hour that arrive at the start of the cycle
 * @param endRate vehicles per hour at its planned end. The rate changes evenly in between.
 * @param turns what share of the traffic takes each turn, in whole percent, or empty for the usual shares of
 *     whatever the road permits. They may have a wrong total or need a turn that is not permitted, which
 *     {@link #problems} tells. Unmodifiable.
 */
public record ArmDemand(int queue, int startRate, int endRate, Map<Turn, Integer> turns) {
    public static final int MAX_QUEUE = 60;
    /** In vehicles per hour. More than any arm can release, so the rest has to wait. */
    public static final int MAX_RATE = 3600;
    public static final int TOTAL = 100;

    /** How often each turn is taken where all are permitted. Without one, the others keep their proportions. */
    private static final Map<Turn, Integer> USUAL = Map.of(Turn.LEFT, 20, Turn.STRAIGHT, 60, Turn.RIGHT, 20);

    /** @throws IllegalArgumentException if a number is out of its range */
    public ArmDemand {
        requireRange(queue, MAX_QUEUE, "Waiting vehicles");
        requireRange(startRate, MAX_RATE, "Arrivals per hour");
        requireRange(endRate, MAX_RATE, "Arrivals per hour");
        Map<Turn, Integer> copy = new EnumMap<>(Turn.class);
        copy.putAll(turns);
        copy.values().forEach(share -> requireRange(share, TOTAL, "The share of a turn"));
        turns = Collections.unmodifiableMap(copy);
    }

    static void requireRange(long value, long max, String name) {
        if (value < 0 || value > max)
            throw new IllegalArgumentException(name + " must be 0 to " + max + ": " + value);
    }

    public ArmDemand withQueue(int queue) {
        return new ArmDemand(queue, startRate, endRate, turns);
    }

    public ArmDemand withRates(int startRate, int endRate) {
        return new ArmDemand(queue, startRate, endRate, turns);
    }

    /** @param turns empty to go back to the usual shares */
    public ArmDemand withTurns(Map<Turn, Integer> turns) {
        return new ArmDemand(queue, startRate, endRate, turns);
    }

    /** Whether the shares follow what the road permits, instead of having been chosen. */
    public boolean usualTurns() {
        return turns.isEmpty();
    }

    /** The share of every turn on a road, in the order of {@link Turn}. Unmodifiable. */
    public Map<Turn, Integer> turnsOn(RoadLayout road, Approach approach) {
        Map<Turn, Integer> shares = new EnumMap<>(Turn.class);
        for (Turn turn : Turn.values()) shares.put(turn, turns.getOrDefault(turn, 0));
        if (usualTurns()) {
            List<Turn> permitted = permitted(road, approach);
            int sum = permitted.stream().mapToInt(USUAL::get).sum();
            int left = TOTAL;
            for (int i = 0; i < permitted.size(); i++) {
                // The last one gets what is left, so that the total is exact.
                int share = i == permitted.size() - 1 ? left : TOTAL * USUAL.get(permitted.get(i)) / sum;
                shares.put(permitted.get(i), share);
                left -= share;
            }
        }
        return Collections.unmodifiableMap(shares);
    }

    private static List<Turn> permitted(RoadLayout road, Approach approach) {
        return RoadScenario.movements(road).stream().filter(movement -> movement.approach() == approach)
                .map(Movement::turn).toList();
    }

    /** What has to change before this traffic can use an arm of a road, for display. */
    List<String> problems(RoadLayout road, Approach approach) {
        if (usualTurns()) return List.of();
        List<String> problems = new ArrayList<>();
        int total = turns.values().stream().mapToInt(Integer::intValue).sum();
        if (total != TOTAL)
            problems.add("The turn shares from " + RoadNames.of(approach) + " add up to " + total + " %. "
                    + (total < TOTAL ? "Add " + (TOTAL - total) : "Take away " + (total - TOTAL))
                    + " % to reach " + TOTAL + " %.");
        List<Turn> permitted = permitted(road, approach);
        turns.forEach((turn, share) -> {
            if (share > 0 && !permitted.contains(turn))
                problems.add(RoadNames.of(new Movement(approach, turn)) + " has " + share
                        + " % of the traffic, but no lane permits it. Set its share to 0 % or permit the turn.");
        });
        return problems;
    }
}
