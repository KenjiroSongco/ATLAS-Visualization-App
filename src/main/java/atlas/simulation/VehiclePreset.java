package atlas.simulation;

import static atlas.simulation.VehicleType.*;
import static java.util.Map.entry;

import java.util.Map;

/** The mixes of vehicles to start from. The shares are illustrative, not counted on a road. */
public enum VehiclePreset {
    CARS_ONLY("Cars only", "The traffic of the demonstrations. Fits every road.",
            Map.of(CAR, 100)),
    PRIVATE_VEHICLES("Private vehicles", "Cars, SUVs, motorcycles, pickups and a few bicycles. Fits every road.",
            Map.of(CAR, 45, SUV, 20, MOTORCYCLE, 25, PICKUP, 8, BICYCLE, 2)),
    CITY_STREETS("City streets", "Adds jeepneys, UV Express vans, tricycles and a few trucks. "
            + "Fits every road preset.",
            Map.of(CAR, 30, SUV, 12, MOTORCYCLE, 22, PICKUP, 5, TRUCK, 3, TRADITIONAL_JEEPNEY, 10,
                    MODERN_JEEPNEY, 5, UV_EXPRESS, 5, TRICYCLE, 6, BICYCLE, 2)),
    ALL_TYPES("All types with buses", "Buses need wide lanes and corners, such as those of the "
            + "Major intersection preset.",
            Map.ofEntries(entry(CAR, 28), entry(SUV, 12), entry(MOTORCYCLE, 20), entry(PICKUP, 5),
                    entry(TRUCK, 5), entry(TRADITIONAL_JEEPNEY, 9), entry(MODERN_JEEPNEY, 5),
                    entry(UV_EXPRESS, 5), entry(BUS, 5), entry(TRICYCLE, 4), entry(BICYCLE, 2)));

    private final String title;
    private final String description;
    private final VehicleMix mix;

    VehiclePreset(String title, String description, Map<VehicleType, Integer> shares) {
        this.title = title;
        this.description = description;
        mix = new VehicleMix(shares);
    }

    /** For display. */
    public String title() {
        return title;
    }

    /** What is in it and where it fits, for display. */
    public String description() {
        return description;
    }

    public VehicleMix mix() {
        return mix;
    }
}
