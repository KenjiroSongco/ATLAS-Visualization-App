package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The library of vehicles, their shares and drawing vehicles from them. */
class VehicleMixTest {
    private static void assertRejected(Map<VehicleType, Integer> shares, String message) {
        var error = assertThrows(IllegalArgumentException.class, () -> new VehicleMix(shares));
        assertEquals(message, error.getMessage());
    }

    @Test void theLibraryHasEveryTypeAndEachIsDifferent() {
        assertEquals(List.of("Cars", "SUVs", "Motorcycles", "Pickups", "Trucks", "Traditional jeepneys",
                "Modern jeepneys", "UV Express vans", "Buses", "Tricycles", "Bicycles"),
                Arrays.stream(VehicleType.values()).map(VehicleType::title).toList());
        List<ToDoubleFunction<VehicleType>> properties = List.of(VehicleType::length, VehicleType::width,
                VehicleType::wheelbase, VehicleType::acceleration, VehicleType::topSpeed);
        for (int i = 0; i < properties.size(); i++) {
            double[] values = Arrays.stream(VehicleType.values()).mapToDouble(properties.get(i)).toArray();
            assertTrue(Arrays.stream(values).allMatch(value -> value > 0), "property " + i);
            assertEquals(values.length, Arrays.stream(values).distinct().count(), "property " + i);
        }
        for (VehicleType type : VehicleType.values()) {
            assertTrue(type.wheelbase() < type.length(), type.toString());
            assertTrue(type.width() < type.length(), type.toString());
        }
    }

    @ParameterizedTest
    @EnumSource(VehiclePreset.class)
    void presetsAddUpToExactlyOneHundred(VehiclePreset preset) {
        assertEquals(100, preset.mix().shares().values().stream().mapToInt(Integer::intValue).sum());
        assertFalse(preset.description().isBlank());
    }

    @Test void onePresetHasEveryType() {
        assertEquals(EnumSet.allOf(VehicleType.class), VehiclePreset.ALL_TYPES.mix().types());
    }

    @Test void otherTotalsAreRejectedWithTheDifference() {
        assertRejected(Map.of(VehicleType.CAR, 60, VehicleType.BUS, 35),
                "The vehicle shares add up to 95 %. Add 5 % to reach 100 %.");
        assertRejected(Map.of(VehicleType.CAR, 60, VehicleType.BUS, 41),
                "The vehicle shares add up to 101 %. Take away 1 % to reach 100 %.");
        assertRejected(Map.of(), "The vehicle shares add up to 0 %. Add 100 % to reach 100 %.");
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 101})
    void sharesOutsideOfTheRangeAreRejected(int share) {
        assertRejected(Map.of(VehicleType.BUS, share), "The share of buses must be a whole number from 0 to 100.");
    }

    @Test void aNegativeShareIsRejectedEvenIfTheTotalIsRight() {
        assertThrows(IllegalArgumentException.class,
                () -> new VehicleMix(Map.of(VehicleType.BUS, -10, VehicleType.CAR, 60, VehicleType.SUV, 50)));
    }

    @Test void aMixCannotChange() {
        Map<VehicleType, Integer> shares = new EnumMap<>(VehicleType.class);
        shares.put(VehicleType.CAR, 70);
        shares.put(VehicleType.TRICYCLE, 30);
        shares.put(VehicleType.BUS, 0);
        var mix = new VehicleMix(shares);
        shares.put(VehicleType.CAR, 1);
        assertEquals(70, mix.share(VehicleType.CAR));
        assertEquals(0, mix.share(VehicleType.BUS));
        assertEquals(Set.of(VehicleType.CAR, VehicleType.TRICYCLE), mix.types(), "no share, no vehicles");
        assertEquals(new VehicleMix(Map.of(VehicleType.TRICYCLE, 30, VehicleType.CAR, 70)), mix);
        assertThrows(UnsupportedOperationException.class, () -> mix.shares().put(VehicleType.CAR, 1));
        assertThrows(UnsupportedOperationException.class, () -> mix.types().clear());
    }

    @Test void theSameSeedDrawsTheSameVehicles() {
        VehicleMix mix = VehiclePreset.ALL_TYPES.mix();
        List<VehicleType> drawn = mix.sample(500, 56);
        assertEquals(500, drawn.size());
        assertEquals(drawn, mix.sample(500, 56));
        assertEquals(drawn.subList(0, 100), mix.sample(100, 56), "a longer draw starts the same");
        assertNotEquals(drawn, mix.sample(500, 57));
    }

    @Test void vehiclesAreDrawnInProportionToTheirShares() {
        VehicleMix mix = VehiclePreset.ALL_TYPES.mix();
        int count = 20_000;
        List<VehicleType> drawn = mix.sample(count, 1);
        for (VehicleType type : VehicleType.values())
            assertEquals(mix.share(type), 100.0 * Collections.frequency(drawn, type) / count, 1.5, type.toString());
        assertEquals(Set.of(VehicleType.CAR), Set.copyOf(VehiclePreset.CARS_ONLY.mix().sample(200, 1)));
    }
}
