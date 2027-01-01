package atlas.ui.viewport;

import atlas.road.Point;
import atlas.simulation.Vehicle;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** The rectangle that a vehicle covers, turned as the vehicle is. Lengths are in metres. */
public final class VehicleBox {
    private VehicleBox() {}

    /** The corners in order, each side moved outwards by a margin. */
    static List<Point> corners(Vehicle vehicle, double margin) {
        Point centre = vehicle.centre();
        Point heading = vehicle.heading();
        double along = vehicle.length() / 2 + margin;
        double across = vehicle.width() / 2 + margin;
        return Stream.of(new double[] {1, 1}, new double[] {1, -1}, new double[] {-1, -1}, new double[] {-1, 1})
                .map(side -> new Point(
                        centre.x() + side[0] * along * heading.x() - side[1] * across * heading.y(),
                        centre.y() + side[0] * along * heading.y() + side[1] * across * heading.x())).toList();
    }

    /** How far a place is outside the rectangle, by its furthest side. Negative inside. */
    private static double outside(Vehicle vehicle, Point place) {
        double x = place.x() - vehicle.centre().x();
        double y = place.y() - vehicle.centre().y();
        Point heading = vehicle.heading();
        return Math.max(Math.abs(x * heading.x() + y * heading.y()) - vehicle.length() / 2,
                Math.abs(y * heading.x() - x * heading.y()) - vehicle.width() / 2);
    }

    /**
     * The vehicle at a place, if there is one.
     *
     * @param slack how far beside a vehicle still counts, as small ones are hard to hit
     */
    public static Optional<Vehicle> at(List<Vehicle> vehicles, Point place, double slack) {
        return vehicles.stream().filter(vehicle -> outside(vehicle, place) <= slack)
                .min(Comparator.comparingDouble(vehicle -> outside(vehicle, place)));
    }
}
