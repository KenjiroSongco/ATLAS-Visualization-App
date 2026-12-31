package atlas.road;

import java.util.Objects;

/** One way through the intersection: the arm a vehicle arrives on and where it turns. */
public record Movement(Approach approach, Turn turn) {
    public Movement {
        Objects.requireNonNull(approach, "approach");
        Objects.requireNonNull(turn, "turn");
    }

    public Approach exit() {
        return turn.exit(approach);
    }

    /**
     * Whether both may be used at once on the paths of {@link MovementPath}. Traffic from one arm never
     * crosses itself. Opposing traffic is compatible if both sides turn left, as they pass in front of
     * each other, or if neither does. Everything else is treated as a conflict.
     */
    public boolean compatibleWith(Movement other) {
        if (approach == other.approach) return true;
        boolean opposing = Turn.STRAIGHT.exit(approach) == other.approach;
        return opposing && (turn == Turn.LEFT) == (other.turn == Turn.LEFT);
    }
}
