package atlas.ui.viewport;

import atlas.road.Point;
import java.util.Objects;

/**
 * The part of the intersection the user has chosen to look at. It does not depend on the size of the
 * viewport, so it is kept when the size changes; {@link #camera} turns it into pixels.
 *
 * <p>Values outside the limits are moved to the nearest allowed ones. The view stays inside the
 * square that a fitted view shows, so at a zoom of 1 it is always centred.
 *
 * @param zoom 1 for a fitted view, up to {@link #MAX_ZOOM} times larger
 * @param centre the world position shown in the middle of the viewport
 */
public record View(double zoom, Point centre) {
    public static final double MAX_ZOOM = 4;
    /** Half the side of the square that {@link Camera#fit} always shows. */
    private static final double HALF_FIT_METRES = 30;
    /** Zooming in and out again may miss 1 by a rounding error, which must still count as fitted. */
    private static final double ROUNDING = 1e-9;

    /** Exactly what {@link Camera#fit} shows. */
    public static final View FIT = new View(1, new Point(0, 0));

    public View {
        Objects.requireNonNull(centre, "centre");
        zoom = limitZoom(zoom);
        double reach = HALF_FIT_METRES - HALF_FIT_METRES / zoom;
        centre = new Point(Math.clamp(centre.x(), -reach, reach), Math.clamp(centre.y(), -reach, reach));
    }

    private static double limitZoom(double zoom) {
        if (Double.isNaN(zoom)) throw new IllegalArgumentException("Zoom must be a number");
        return zoom < 1 + ROUNDING ? 1 : Math.min(zoom, MAX_ZOOM);
    }

    /** The camera that shows this view in a viewport of the given size in logical pixels. */
    public Camera camera(double width, double height) {
        return new Camera(width, height, centre, Camera.fit(width, height).pixelsPerMetre() * zoom);
    }

    /**
     * Multiplies the zoom and keeps the world position at (x, y) in the viewport where it is, as far
     * as the limits allow.
     */
    public View zoomedAt(double factor, double x, double y, double width, double height) {
        double newZoom = limitZoom(zoom * factor);
        if (newZoom == zoom) return this;
        Point anchor = camera(width, height).toWorld(x, y);
        double scale = Camera.fit(width, height).pixelsPerMetre() * newZoom;
        return new View(newZoom, new Point(
                anchor.x() - (x - width / 2) / scale, anchor.y() - (y - height / 2) / scale));
    }

    /** Moves the drawing by a distance in logical pixels, to the right and down if positive. */
    public View panned(double dx, double dy, double width, double height) {
        double scale = camera(width, height).pixelsPerMetre();
        return new View(zoom, new Point(centre.x() - dx / scale, centre.y() - dy / scale));
    }
}
