package atlas.road;

/** An arm of the intersection, named for where its traffic arrives from. Listed clockwise. */
public enum Approach {
    NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

    private final Point outward;

    Approach(double x, double y) {
        outward = new Point(x, y);
    }

    /** The unit direction from the centre along this arm. Arriving traffic heads the other way. */
    public Point outward() {
        return outward;
    }

    /**
     * Finds a point on this arm.
     *
     * @param distance metres from the intersection centre along the arm
     * @param offset metres from the road's centre line, positive to the right of arriving traffic,
     *     which is the inbound side, and negative on the outbound side
     */
    public Point pointAt(double distance, double offset) {
        return new Point(outward.x() * distance + outward.y() * offset,
                outward.y() * distance - outward.x() * offset);
    }
}
