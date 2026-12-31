package atlas.road;

/**
 * The layouts to start from. As in {@link StandardUrban}, the dimensions are illustrative and not taken
 * from a road design standard.
 */
public enum RoadPreset {
    RESIDENTIAL("Residential", 1, 1, 4),
    /** The same road as {@link StandardUrban}. */
    STANDARD_URBAN("Standard urban", 2, 2, 4),
    DEDICATED_TURNS("Dedicated turns", 3, 3, 6),
    MAJOR_INTERSECTION("Major intersection", 4, 4, 8),
    /** A wide road from north to south that crosses a narrow one. */
    ASYMMETRIC("Asymmetric", 3, 1, 6);

    private static final double LANE_WIDTH = 3.5;

    private final String title;
    private final RoadLayout layout;

    /** @param northSouth lanes each way on the north and south arms */
    RoadPreset(String title, int northSouth, int eastWest, double cornerRadius) {
        this.title = title;
        layout = RoadLayout.symmetric(northSouth, eastWest, LANE_WIDTH, cornerRadius);
    }

    /** For display. */
    public String title() {
        return title;
    }

    public RoadLayout layout() {
        return layout;
    }
}
