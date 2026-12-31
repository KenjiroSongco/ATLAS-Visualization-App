package atlas.ui;

import java.util.List;

/**
 * Decides window sizes and layout density. All sizes are JavaFX logical pixels, so display scaling
 * is already accounted for. Uses no JavaFX classes, so it can be tested without a display.
 */
final class WindowPolicy {
    /** How tightly the dashboard is laid out. atlas.css holds the sizes for each. */
    enum Density {
        REGULAR(), COMPACT("compact"), CONSTRAINED("compact", "constrained");

        private final List<String> styleClasses;

        Density(String... styleClasses) {
            this.styleClasses = List.of(styleClasses);
        }

        /** Constrained adjusts compact, so it has both classes. Regular has none. */
        List<String> styleClasses() {
            return styleClasses;
        }
    }

    record Size(double width, double height) {}

    /** The content size to open with. When maximized, it is the size to restore to. */
    record Opening(double width, double height, boolean maximized) {}

    /** Content size of the approved design. */
    private static final Size DESIGN = new Size(1440, 900);
    private static final Size REGULAR_FROM = new Size(1400, 900);
    private static final Size COMPACT_FROM = new Size(1000, 640);

    /** Includes the title bar and borders. */
    private static final Size MINIMUM_WINDOW = new Size(1024, 528);
    /** Room for the title bar and borders. Windows 11 uses about 14x40. */
    private static final Size FRAME = new Size(16, 40);

    private static final double VIEWPORT_MIN_HEIGHT = 180;
    private static final double DOCK_MIN_HEIGHT = 100;

    private WindowPolicy() {}

    static Density density(double sceneWidth, double sceneHeight) {
        if (reaches(REGULAR_FROM, sceneWidth, sceneHeight)) return Density.REGULAR;
        return reaches(COMPACT_FROM, sceneWidth, sceneHeight) ? Density.COMPACT : Density.CONSTRAINED;
    }

    private static boolean reaches(Size threshold, double width, double height) {
        return width >= threshold.width() && height >= threshold.height();
    }

    /** Whether the top bar has room for the words beside the name. Every supported window does. */
    static boolean fitsSubtitle(double sceneWidth) {
        return sceneWidth >= COMPACT_FROM.width();
    }

    /**
     * The tallest Analytics dock that leaves the viewport its minimum height. In windows too short
     * for both minimums the dock keeps its own, and the viewport gives way.
     */
    static double dockLimit(double availableHeight, double gap) {
        return Math.max(DOCK_MIN_HEIGHT, availableHeight - gap - VIEWPORT_MIN_HEIGHT);
    }

    /** The smallest outer window size, never larger than the screen's usable area. */
    static Size minimumWindow(double usableWidth, double usableHeight) {
        return new Size(Math.min(MINIMUM_WINDOW.width(), usableWidth),
                Math.min(MINIMUM_WINDOW.height(), usableHeight));
    }

    /** Opens at the design size if the whole window fits on the screen, and maximized if not. */
    static Opening opening(double usableWidth, double usableHeight) {
        double width = Math.min(DESIGN.width(), usableWidth - FRAME.width());
        double height = Math.min(DESIGN.height(), usableHeight - FRAME.height());
        return new Opening(width, height, !reaches(DESIGN, width, height));
    }
}
