package atlas.simulation;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

/**
 * What share of the traffic each type of vehicle has. The shares always add up to exactly 100 %.
 *
 * @param shares in whole percent, in the order of {@link VehicleType}. Types without a share are left
 *     out. Unmodifiable.
 */
public record VehicleMix(Map<VehicleType, Integer> shares) {
    public static final int TOTAL = 100;

    /** @throws IllegalArgumentException if the shares cannot be used, saying why */
    public VehicleMix {
        shares = checked(shares);
        List<String> problems = problems(shares);
        if (!problems.isEmpty()) throw new IllegalArgumentException(String.join(" ", problems));
    }

    /** An unmodifiable copy without the types that have no share. The total may still be wrong. */
    static Map<VehicleType, Integer> checked(Map<VehicleType, Integer> shares) {
        Map<VehicleType, Integer> copy = new EnumMap<>(VehicleType.class);
        shares.forEach((type, share) -> {
            if (share < 0 || share > TOTAL) throw new IllegalArgumentException(rangeAdvice(type));
            if (share > 0) copy.put(type, share);
        });
        return Collections.unmodifiableMap(copy);
    }

    /** What to do about a share that cannot be used, for display. */
    public static String rangeAdvice(VehicleType type) {
        return "The share of " + type.plural() + " must be a whole number from 0 to " + TOTAL + ".";
    }

    public static int total(Map<VehicleType, Integer> shares) {
        return shares.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** What has to change before the shares make a mix. */
    static List<String> problems(Map<VehicleType, Integer> shares) {
        int total = total(shares);
        if (total == TOTAL) return List.of();
        String advice = total < TOTAL ? "Add " + (TOTAL - total) : "Take away " + (total - TOTAL);
        return List.of("The vehicle shares add up to " + total + " %. " + advice + " % to reach " + TOTAL + " %.");
    }

    /** In percent, or 0 if there are no such vehicles. */
    public int share(VehicleType type) {
        return shares.getOrDefault(type, 0);
    }

    /** The types that have a share. Unmodifiable. */
    public Set<VehicleType> types() {
        return shares.keySet();
    }

    /** Draws one vehicle. Takes exactly one number from the generator, whatever the mix is. */
    public VehicleType sample(Random random) {
        int drawn = random.nextInt(TOTAL);
        for (Map.Entry<VehicleType, Integer> entry : shares.entrySet()) {
            drawn -= entry.getValue();
            if (drawn < 0) return entry.getKey();
        }
        throw new AssertionError("The shares add up to " + TOTAL);
    }

    /** Draws vehicles one after the other. The same seed always gives the same ones. Unmodifiable. */
    public List<VehicleType> sample(int count, long seed) {
        var random = new Random(seed);
        return Stream.generate(() -> sample(random)).limit(count).toList();
    }
}
