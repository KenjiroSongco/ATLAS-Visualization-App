package atlas.road;

import java.util.List;

/**
 * The lanes of one arm.
 *
 * @param inbound what each arriving lane is for, from the road's centre line out. Unmodifiable.
 * @param outboundLanes how many lanes leave the intersection
 */
public record ArmLayout(List<LaneUse> inbound, int outboundLanes) {
    public static final int MIN_LANES = 1;
    public static final int MAX_LANES = 4;

    public ArmLayout {
        inbound = List.copyOf(inbound);
        requireLanes(inbound.size(), "inbound");
        requireLanes(outboundLanes, "outbound");
    }

    static void requireLanes(int lanes, String name) {
        if (lanes < MIN_LANES || lanes > MAX_LANES)
            throw new IllegalArgumentException("An arm needs " + MIN_LANES + " to " + MAX_LANES + " "
                    + name + " lanes: " + lanes);
    }

    public int inboundLanes() {
        return inbound.size();
    }
}
