package atlas.road;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * What one inbound lane may be used for.
 *
 * @param targets the index of the outbound lane that each permitted turn leads to. A turn that is missing
 *     is prohibited. Unmodifiable, in the order of {@link Turn}.
 */
public record LaneUse(Map<Turn, Integer> targets) {
    /** How a lane treats one turn. */
    public enum Permission {
        PROHIBITED,
        /** The lane is for this turn alone. */
        DEDICATED,
        /** The lane is for this turn and at least one other. */
        SHARED
    }

    /** Every turn is prohibited. */
    public static final LaneUse CLOSED = new LaneUse(Map.of());

    public LaneUse {
        EnumMap<Turn, Integer> copy = new EnumMap<>(Turn.class);
        copy.putAll(targets);
        copy.forEach((turn, target) -> {
            if (target == null || target < 0)
                throw new IllegalArgumentException(turn + " needs a lane index of at least 0: " + target);
        });
        targets = Collections.unmodifiableMap(copy);
    }

    public Permission permission(Turn turn) {
        if (!targets.containsKey(turn)) return Permission.PROHIBITED;
        return targets.size() == 1 ? Permission.DEDICATED : Permission.SHARED;
    }

    /** Permits a turn, or changes the outbound lane it leads to. */
    public LaneUse with(Turn turn, int target) {
        EnumMap<Turn, Integer> changed = new EnumMap<>(Turn.class);
        changed.putAll(targets);
        changed.put(turn, target);
        return new LaneUse(changed);
    }

    /** Prohibits a turn. */
    public LaneUse without(Turn turn) {
        EnumMap<Turn, Integer> changed = new EnumMap<>(Turn.class);
        changed.putAll(targets);
        changed.remove(turn);
        return new LaneUse(changed);
    }
}
