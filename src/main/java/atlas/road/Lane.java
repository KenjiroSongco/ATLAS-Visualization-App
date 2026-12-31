package atlas.road;

import java.util.Objects;

/**
 * One lane of an arm, for right-hand traffic.
 *
 * @param index 0 beside the road's centre line, counting out towards the curb
 * @param width in metres, the same for every lane between this one and the centre line
 */
public record Lane(Approach approach, Flow flow, int index, double width) {
    /** Whether traffic is arriving at the intersection or leaving it. */
    public enum Flow { INBOUND, OUTBOUND }

    public Lane {
        Objects.requireNonNull(approach, "approach");
        Objects.requireNonNull(flow, "flow");
        if (index < 0) throw new IllegalArgumentException("Lane index must not be negative: " + index);
        if (!Double.isFinite(width) || width <= 0)
            throw new IllegalArgumentException("Lane width must be positive: " + width);
    }

    /** The unit direction of travel. */
    public Point heading() {
        Point outward = approach.outward();
        return flow == Flow.OUTBOUND ? outward : new Point(-outward.x(), -outward.y());
    }

    /** The point on this lane's centreline at a distance in metres from the intersection centre. */
    public Point centreAt(double distance) {
        if (!Double.isFinite(distance) || distance < 0)
            throw new IllegalArgumentException("Distance must not be negative: " + distance);
        double offset = (index + 0.5) * width;
        return approach.pointAt(distance, flow == Flow.INBOUND ? offset : -offset);
    }
}
