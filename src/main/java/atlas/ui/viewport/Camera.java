package atlas.ui.viewport;

import atlas.road.Point;
import java.util.Objects;

/**
 * Converts between world positions in metres and positions in the viewport, which are logical pixels
 * from its top-left corner. Both have +x to the right (east) and +y down (south), so nothing is
 * flipped. Results are not rounded.
 *
 * @param width viewport width in logical pixels
 * @param height viewport height in logical pixels
 * @param centre the world position shown in the middle of the viewport
 * @param pixelsPerMetre logical pixels per metre, the same in both directions
 */
public record Camera(double width, double height, Point centre, double pixelsPerMetre) {
    /** Side of the square around the intersection centre that a fitted view always shows. */
    private static final double FIT_METRES = 60;

    public Camera {
        requirePositive(width, "Viewport width");
        requirePositive(height, "Viewport height");
        Objects.requireNonNull(centre, "centre");
        requirePositive(pixelsPerMetre, "Pixels per metre");
    }

    /** The intersection centre in the middle, with 60 m across the shorter side. */
    public static Camera fit(double width, double height) {
        return new Camera(width, height, new Point(0, 0), Math.min(width, height) / FIT_METRES);
    }

    public double screenX(double worldX) {
        return requireFinite(width / 2 + (worldX - centre.x()) * pixelsPerMetre);
    }

    public double screenY(double worldY) {
        return requireFinite(height / 2 + (worldY - centre.y()) * pixelsPerMetre);
    }

    public Point toWorld(double screenX, double screenY) {
        return new Point(centre.x() + (screenX - width / 2) / pixelsPerMetre,
                centre.y() + (screenY - height / 2) / pixelsPerMetre);
    }

    private static void requirePositive(double value, String name) {
        if (!Double.isFinite(value) || value <= 0)
            throw new IllegalArgumentException(name + " must be positive: " + value);
    }

    /** Also catches a world position that was not finite, since the result is not either. */
    private static double requireFinite(double position) {
        if (!Double.isFinite(position))
            throw new IllegalArgumentException("Screen position must be finite: " + position);
        return position;
    }
}
