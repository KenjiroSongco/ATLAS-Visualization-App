package atlas.ui.viewport;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.Point;
import atlas.simulation.Vehicle;
import atlas.simulation.VehicleType;
import java.util.List;
import org.junit.jupiter.api.Test;

/** M5.9-A01 without a display: which vehicle is at a place, and what the marks over the traffic stand for. */
class VehicleBoxTest {
    /** 4 m long and 2 m wide. */
    private static Vehicle car(int id, double x, double y, double degrees, double speed) {
        double angle = Math.toRadians(degrees);
        return new Vehicle(id, VehicleType.CAR, Approach.NORTH, 0, speed, 4, 2, new Point(x, y),
                new Point(Math.cos(angle), Math.sin(angle)), false, 0);
    }

    private static int at(List<Vehicle> vehicles, double x, double y, double slack) {
        return VehicleBox.at(vehicles, new Point(x, y), slack).map(Vehicle::id).orElse(-1);
    }

    @Test void aVehicleIsHitOnItsTurnedRectangle() {
        var east = List.of(car(1, 10, 20, 0, 0));
        assertEquals(1, at(east, 11.9, 20.9, 0));
        assertEquals(-1, at(east, 12.1, 20, 0), "before it");
        assertEquals(-1, at(east, 10, 21.1, 0), "beside it");
        var south = List.of(car(1, 10, 20, 90, 0));
        assertEquals(1, at(south, 10.9, 21.9, 0));
        assertEquals(-1, at(south, 11.9, 20.9, 0), "as wide as it is long only when unturned");
        var diagonal = List.of(car(1, 0, 0, 45, 0));
        assertEquals(1, at(diagonal, 1.3, 1.3, 0), "towards its front");
        assertEquals(-1, at(diagonal, 1.3, -1.3, 0), "as far to its side");
    }

    @Test void aNearMissCountsAndTheBestHitWins() {
        var vehicles = List.of(car(1, 0, 0, 0, 0), car(2, 5, 0, 0, 0));
        assertEquals(1, at(vehicles, 2.3, 0, 0.5));
        assertEquals(2, at(vehicles, 2.7, 0, 0.5), "the nearer of two");
        assertEquals(2, at(vehicles, 3.1, 0, 2), "a hit before a near miss");
        assertEquals(-1, at(vehicles, 0, 1.6, 0.5));
        assertEquals(-1, at(List.of(), 0, 0, 10));
    }

    @Test void theCornersEncloseTheVehicleAndItsMargin() {
        for (Point corner : VehicleBox.corners(car(1, 3, 4, 90, 0), 0.5)) {
            assertEquals(1.5, Math.abs(corner.x() - 3), 1e-9);
            assertEquals(2.5, Math.abs(corner.y() - 4), 1e-9);
        }
    }

    @Test void slowIsAtMostFiveKilometresPerHour() {
        assertTrue(car(1, 0, 0, 0, 0).slow() && car(1, 0, 0, 0, 0).stopped());
        assertTrue(car(1, 0, 0, 0, 4.99 / 3.6).slow());
        assertFalse(car(1, 0, 0, 0, 4.99 / 3.6).stopped());
        assertFalse(car(1, 0, 0, 0, 5.01 / 3.6).slow());
    }

    @Test void theGridGetsFinerAndTheScaleStaysShort() {
        assertEquals(10, WorkspaceOverlay.gridMetres(4));
        assertEquals(5, WorkspaceOverlay.gridMetres(16));
        for (double pixelsPerMetre = 0.5; pixelsPerMetre <= 300; pixelsPerMetre *= 1.1) {
            double metres = WorkspaceOverlay.scaleMetres(pixelsPerMetre);
            assertTrue(metres * pixelsPerMetre <= 72, metres + " m at " + pixelsPerMetre);
        }
    }

    @Test void theScaleGoesBelowAMetreOnLargeScreens() {
        assertEquals("10 m, grid 10", WorkspaceOverlay.scaleText(7));
        assertEquals("1 m, grid 5", WorkspaceOverlay.scaleText(72));
        double closest = new View(View.MAX_ZOOM, new Point(0, 0)).camera(3840, 2160).pixelsPerMetre();
        assertEquals(144, closest, 1e-9);
        assertEquals("0.5 m, grid 5", WorkspaceOverlay.scaleText(closest));
    }

    @Test void nothingIsDrawnUntilSomethingIsMarked() {
        var overlay = new WorkspaceOverlay();
        assertTrue(overlay.isEmpty());
        overlay.setGrid(true);
        assertFalse(overlay.isEmpty());
        assertFalse(overlay.marksVehicles(), "the grid needs no vehicles");
        overlay.setGrid(false);
        overlay.show(List.of(), car(1, 0, 0, 0, 0));
        assertFalse(overlay.isEmpty());
    }
}
