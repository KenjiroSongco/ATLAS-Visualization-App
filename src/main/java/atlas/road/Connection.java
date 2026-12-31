package atlas.road;

import java.util.Objects;

/**
 * A movement from one inbound lane to one outbound lane.
 *
 * @param lane index of the inbound lane on the arm that the movement starts from
 * @param target index of the outbound lane on the arm that it leaves by
 */
public record Connection(Movement movement, int lane, int target) {
    public Connection {
        Objects.requireNonNull(movement, "movement");
        if (lane < 0 || target < 0)
            throw new IllegalArgumentException("Lane indices must not be negative: " + lane + ", " + target);
    }
}
