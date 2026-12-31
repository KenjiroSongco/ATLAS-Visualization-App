package atlas.road;

/**
 * The Standard Urban preset: four lanes per road, two each way, 14 m wide in total.
 *
 * <p>The dimensions are illustrative. They were chosen for a clear, plausible drawing and are not
 * taken from a surveyed intersection or a road design standard.
 */
public final class StandardUrban {
    private static final int LANES_EACH_WAY = 2;
    private static final double LANE_WIDTH = 3.5;
    private static final double CORNER_RADIUS = 4;
    private static final double CROSSWALK_NEAR = 11;
    private static final double CROSSWALK_FAR = 14;
    private static final double STOP_LINE = 15;

    public static final IntersectionGeometry GEOMETRY = new IntersectionGeometry(
            LANES_EACH_WAY, LANES_EACH_WAY, LANE_WIDTH,
            CORNER_RADIUS, CROSSWALK_NEAR, CROSSWALK_FAR, STOP_LINE);

    private StandardUrban() {}
}
