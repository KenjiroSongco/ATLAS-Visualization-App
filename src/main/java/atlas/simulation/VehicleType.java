package atlas.simulation;

/**
 * The kinds of vehicles that traffic can be made of. The numbers are illustrative: they are plausible for
 * each kind and tell the kinds apart, but they are not measured or taken from a standard.
 */
public enum VehicleType {
    CAR("cars", 4.4, 1.78, 2.6, 2.1, 13),
    SUV("SUVs", 4.8, 1.86, 2.8, 1.9, 12.5),
    MOTORCYCLE("motorcycles", 2, 0.75, 1.3, 2.8, 14),
    PICKUP("pickups", 5.3, 1.88, 3.2, 1.8, 12),
    TRUCK("trucks", 8.5, 2.4, 4.8, 1, 10),
    TRADITIONAL_JEEPNEY("traditional jeepneys", 6.2, 2, 3.4, 1.3, 10.5),
    MODERN_JEEPNEY("modern jeepneys", 7, 2.2, 3.9, 1.4, 11),
    UV_EXPRESS("UV Express vans", 5.2, 1.9, 3.1, 1.7, 11.5),
    BUS("buses", 11, 2.5, 6, 0.9, 9.5),
    TRICYCLE("tricycles", 2.6, 1.6, 1.6, 1.2, 7.5),
    BICYCLE("bicycles", 1.8, 0.6, 1.05, 0.8, 4.5);

    private final String plural;
    private final double length;
    private final double width;
    private final double wheelbase;
    private final double acceleration;
    private final double topSpeed;

    VehicleType(String plural, double length, double width, double wheelbase, double acceleration,
            double topSpeed) {
        this.plural = plural;
        this.length = length;
        this.width = width;
        this.wheelbase = wheelbase;
        this.acceleration = acceleration;
        this.topSpeed = topSpeed;
    }

    /** For use inside a sentence, such as "modern jeepneys". */
    public String plural() {
        return plural;
    }

    /** For display on its own, such as "Modern jeepneys". */
    public String title() {
        return Character.toUpperCase(plural.charAt(0)) + plural.substring(1);
    }

    /** In metres. */
    public double length() {
        return length;
    }

    /** In metres. */
    public double width() {
        return width;
    }

    /** Metres between the axles, which are equally far from the ends of the vehicle. */
    public double wheelbase() {
        return wheelbase;
    }

    /** From a standstill, in metres per second squared. */
    public double acceleration() {
        return acceleration;
    }

    /** In metres per second. */
    public double topSpeed() {
        return topSpeed;
    }
}
