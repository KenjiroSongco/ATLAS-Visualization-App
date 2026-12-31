package atlas.road;

/** A position in metres from the intersection centre, or a unit direction. +x is east, +y is south. */
public record Point(double x, double y) {
    public Point {
        if (!Double.isFinite(x) || !Double.isFinite(y))
            throw new IllegalArgumentException("Coordinates must be finite: " + x + ", " + y);
        // Turns -0.0 into 0.0, which record equality would otherwise treat as different.
        x += 0.0;
        y += 0.0;
    }
}
