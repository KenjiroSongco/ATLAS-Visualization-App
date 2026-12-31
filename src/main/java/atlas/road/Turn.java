package atlas.road;

/** Where a vehicle goes at the intersection, seen from its own direction of travel. */
public enum Turn {
    LEFT(1), STRAIGHT(2), RIGHT(3);

    /** How many arms further clockwise the vehicle leaves, for right-hand traffic. */
    private final int armsClockwise;

    Turn(int armsClockwise) {
        this.armsClockwise = armsClockwise;
    }

    /** The arm on which a vehicle that arrived on the given arm leaves. */
    public Approach exit(Approach from) {
        Approach[] all = Approach.values(); // listed clockwise
        return all[(from.ordinal() + armsClockwise) % all.length];
    }

    /**
     * Whether an inbound lane may be used for this. Left turns are made from the lane beside the centre
     * line and right turns from the lane beside the curb. Both share their lane with traffic going
     * straight on.
     */
    public boolean allowedFrom(int lane, int lanes) {
        return switch (this) {
            case LEFT -> lane == 0;
            case STRAIGHT -> true;
            case RIGHT -> lane == lanes - 1;
        };
    }
}
