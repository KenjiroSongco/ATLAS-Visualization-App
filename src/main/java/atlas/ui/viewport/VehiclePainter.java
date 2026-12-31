package atlas.ui.viewport;

import atlas.simulation.Vehicle;
import java.util.List;
import java.util.stream.Stream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws vehicles from above, each type with an outline and a roof of its own. Expects a graphics state in
 * which coordinates are metres. Everything stays within the length and width of the vehicle, apart from
 * the shadow and the glow of the brake lights.
 */
final class VehiclePainter {
    /** The colours of one car. The roof is a little lighter than the bodywork. */
    private record Finish(Color edge, Color body, Color roof) {
        static Finish of(String web) {
            Color body = Color.web(web);
            return new Finish(body.interpolate(Color.BLACK, 0.4), body, body.interpolate(Color.WHITE, 0.07));
        }

        static List<Finish> all(String... webs) {
            return Stream.of(webs).map(Finish::of).toList();
        }
    }

    private static final List<Finish> CARS = Finish.all("#2b2f34", "#24303d", "#3a3d41", "#3b2d2e", "#2c3832");
    private static final List<Finish> VANS = Finish.all("#d9dad7", "#c9ccce", "#e0ddd4", "#cfd3d1", "#d4d0c8");
    private static final List<Finish> CARGO = Finish.all("#c4c6c4", "#b7bcc0", "#ccc6ba", "#aeb5b0", "#c0bab4");
    private static final List<Finish> STEEL = Finish.all("#aeb4b8", "#b8b9b4", "#a5adb0", "#b3aea6", "#a9b0ab");
    private static final List<Finish> MINIBUSES = Finish.all("#5d7f78", "#6c7f93", "#8a7a5c", "#5f7a62", "#7d6a72");
    private static final List<Finish> BUSES = Finish.all("#7a8894", "#8b8172", "#6f8579", "#8a7274", "#7b7f86");

    private static final Color SHADOW = Color.gray(0, 0.24);
    private static final Color GLASS = Color.web("#cdd8dc");
    private static final Color SIDE_GLASS = Color.web("#a9b6bb");
    private static final Color DARK_GLASS = Color.web("#39444a");
    private static final Color HEADLIGHT = Color.web("#f1ecdc");
    private static final Color TAIL_LIGHT = Color.web("#7d2f2c");
    private static final Color BRAKE_LIGHT = Color.web("#ff4a3d");
    private static final Color BRAKE_GLOW = Color.web("#ff4a3d", 0.3);
    private static final Color TYRE = Color.web("#1b1d1e");
    private static final Color FRAME = Color.web("#5a5f63");
    private static final Color RIDER = Color.web("#4c5966");
    private static final Color HELMET = Color.web("#e3e0d6");
    private static final Color CARGO_BED = Color.web("#16181a");
    private static final Color ROOF_LINE = Color.gray(0, 0.18);
    private static final Color STRIPE = Color.web("#8f4a3f");

    // Lengths are in metres. As elsewhere, the light comes from the north-west.
    private static final double SHADOW_EAST = 0.18;
    private static final double SHADOW_SOUTH = 0.26;
    private static final double CAR_ARC = 1.1;
    private static final double BOX_ARC = 0.5;
    private static final double BODY_EDGE = 0.08;

    private VehiclePainter() {}

    /** Puts the origin in the middle of the vehicle, with +x towards its front and +y to its right. */
    private static void useVehicle(GraphicsContext graphics, Vehicle vehicle, double shiftX, double shiftY) {
        graphics.translate(vehicle.centre().x() + shiftX, vehicle.centre().y() + shiftY);
        graphics.rotate(Math.toDegrees(Math.atan2(vehicle.heading().y(), vehicle.heading().x())));
    }

    private static double arc(Vehicle vehicle) {
        return switch (vehicle.type()) {
            case CAR, SUV, PICKUP -> CAR_ARC;
            case MOTORCYCLE, BICYCLE -> vehicle.width();
            case TRUCK, TRADITIONAL_JEEPNEY, MODERN_JEEPNEY, UV_EXPRESS, BUS, TRICYCLE -> BOX_ARC;
        };
    }

    static void paintShadow(GraphicsContext graphics, Vehicle vehicle) {
        graphics.save();
        useVehicle(graphics, vehicle, SHADOW_EAST, SHADOW_SOUTH);
        fill(graphics, SHADOW, 0, 0, vehicle.length(), vehicle.width(), arc(vehicle));
        graphics.restore();
    }

    /** @param detailed whether the vehicle is shown large enough for its smaller parts */
    static void paint(GraphicsContext graphics, Vehicle vehicle, boolean detailed) {
        graphics.save();
        useVehicle(graphics, vehicle, 0, 0);
        if (vehicle.braking()) fill(graphics, BRAKE_GLOW, -vehicle.length() / 2 - 0.15, 0,
                0.9, vehicle.width() + 0.2, 0.8);
        double length = vehicle.length();
        double width = vehicle.width();
        int variant = vehicle.variant();
        switch (vehicle.type()) {
            case CAR -> paintCar(graphics, length, width, finish(CARS, variant), detailed);
            case SUV -> paintSuv(graphics, length, width, finish(CARS, variant), detailed);
            case PICKUP -> paintPickup(graphics, length, width, finish(CARS, variant));
            case UV_EXPRESS -> paintVan(graphics, length, width, finish(VANS, variant), detailed);
            case TRUCK -> paintTruck(graphics, length, width, finish(CARS, variant), finish(CARGO, variant), detailed);
            case TRADITIONAL_JEEPNEY -> paintJeepney(graphics, length, width, finish(STEEL, variant), detailed);
            case MODERN_JEEPNEY -> paintBus(graphics, length, width, finish(MINIBUSES, variant), 1, detailed);
            case BUS -> paintBus(graphics, length, width, finish(BUSES, variant), 2, detailed);
            case MOTORCYCLE -> paintTwoWheeler(graphics, length, width, 0, TYRE, finish(CARS, variant).body());
            case BICYCLE -> paintTwoWheeler(graphics, length, width, 0, FRAME, RIDER);
            case TRICYCLE -> paintTricycle(graphics, length, width, finish(MINIBUSES, variant));
        }
        paintLights(graphics, vehicle, detailed);
        graphics.restore();
    }

    private static Finish finish(List<Finish> finishes, int variant) {
        return finishes.get(variant % finishes.size());
    }

    private static void paintBody(GraphicsContext graphics, double x, double length, double width, double arc,
            Finish finish) {
        fill(graphics, finish.edge(), x, 0, length, width, arc);
        fill(graphics, finish.body(), x, 0, length - 2 * BODY_EDGE, width - 2 * BODY_EDGE, arc - BODY_EDGE);
    }

    private static void paintCar(GraphicsContext graphics, double length, double width, Finish finish,
            boolean detailed) {
        paintBody(graphics, 0, length, width, CAR_ARC, finish);
        // The windscreen is larger than the rear window and sits behind a long bonnet.
        fill(graphics, GLASS, 0.155 * length, 0, 0.75, width - 0.32, 0.35);
        fill(graphics, GLASS, -0.335 * length, 0, 0.42, width - 0.46, 0.25);
        if (detailed) fillBothSides(graphics, SIDE_GLASS, -0.09 * length, width / 2 - 0.2, 0.32 * length, 0.13, 0.1);
        fill(graphics, finish.roof(), -0.09 * length, 0, 0.36 * length, width - 0.56, 0.35);
    }

    /** Like a car, but the roof reaches almost to the rear and carries rails. */
    private static void paintSuv(GraphicsContext graphics, double length, double width, Finish finish,
            boolean detailed) {
        paintBody(graphics, 0, length, width, CAR_ARC, finish);
        fill(graphics, GLASS, 0.17 * length, 0, 0.75, width - 0.3, 0.35);
        fill(graphics, GLASS, -0.44 * length, 0, 0.3, width - 0.44, 0.2);
        fill(graphics, finish.roof(), -0.15 * length, 0, 0.5 * length, width - 0.42, 0.35);
        if (detailed) fillBothSides(graphics, FRAME, -0.15 * length, width / 2 - 0.36, 0.44 * length, 0.09, 0.09);
    }

    private static void paintPickup(GraphicsContext graphics, double length, double width, Finish finish) {
        paintBody(graphics, 0, length, width, CAR_ARC, finish);
        fill(graphics, GLASS, 0.17 * length, 0, 0.7, width - 0.32, 0.35);
        fill(graphics, finish.roof(), 0.02 * length, 0, 0.2 * length, width - 0.5, 0.3);
        fill(graphics, CARGO_BED, -0.28 * length, 0, 0.35 * length, width - 0.36, 0.2);
        fill(graphics, FRAME, -0.28 * length, 0, 0.35 * length - 0.24, width - 0.6, 0.1);
    }

    /** A pale box with a short nose. */
    private static void paintVan(GraphicsContext graphics, double length, double width, Finish finish,
            boolean detailed) {
        paintBody(graphics, 0, length, width, 0.7, finish);
        fill(graphics, DARK_GLASS, 0.36 * length, 0, 0.6, width - 0.28, 0.3);
        if (detailed) fillBothSides(graphics, DARK_GLASS, -0.08 * length, width / 2 - 0.14, 0.66 * length, 0.12, 0.1);
        fill(graphics, finish.roof(), -0.08 * length, 0, 0.72 * length, width - 0.44, 0.3);
    }

    /** A dark cab, a gap and a pale cargo box. */
    private static void paintTruck(GraphicsContext graphics, double length, double width, Finish cab, Finish cargo,
            boolean detailed) {
        double cabLength = 0.22 * length;
        fill(graphics, TYRE, 0, 0, length - 0.4, 0.5 * width, 0.1);
        paintBody(graphics, (length - cabLength) / 2, cabLength, width - 0.1, BOX_ARC, cab);
        fill(graphics, GLASS, length / 2 - 0.42, 0, 0.42, width - 0.5, 0.2);
        double boxLength = length - cabLength - 0.3;
        double boxAt = -(length - boxLength) / 2;
        paintBody(graphics, boxAt, boxLength, width, 0.2, cargo);
        if (!detailed) return;
        for (int i = 1; i < 4; i++)
            fill(graphics, ROOF_LINE, boxAt - boxLength / 2 + i * boxLength / 4, 0, 0.08, width - 0.3, 0);
    }

    /** A long bonnet of bare metal in front of a long roof with stripes. */
    private static void paintJeepney(GraphicsContext graphics, double length, double width, Finish finish,
            boolean detailed) {
        double hoodLength = 0.24 * length;
        paintBody(graphics, (length - hoodLength) / 2 - 0.1, hoodLength + 0.2, 0.72 * width, 0.4, finish);
        double cabinLength = length - hoodLength;
        double cabinAt = -hoodLength / 2;
        paintBody(graphics, cabinAt, cabinLength, width, 0.25, finish);
        fill(graphics, DARK_GLASS, cabinAt + cabinLength / 2 - 0.25, 0, 0.32, width - 0.3, 0.1);
        fillBothSides(graphics, STRIPE, cabinAt - 0.2, width / 2 - 0.34, cabinLength - 0.7, 0.18, 0.05);
        if (detailed) fill(graphics, ROOF_LINE, cabinAt - 0.2, 0, cabinLength - 0.9, 0.08, 0);
    }

    /** A flat front, windows all around and boxes for the cooling on the roof. */
    private static void paintBus(GraphicsContext graphics, double length, double width, Finish finish, int boxes,
            boolean detailed) {
        paintBody(graphics, 0, length, width, BOX_ARC, finish);
        fill(graphics, DARK_GLASS, length / 2 - 0.35, 0, 0.42, width - 0.3, 0.2);
        if (detailed) fillBothSides(graphics, DARK_GLASS, -0.03 * length, width / 2 - 0.14, 0.84 * length, 0.12, 0.05);
        fill(graphics, finish.body().interpolate(Color.WHITE, 0.3), -0.03 * length, 0, 0.86 * length, width - 0.5, 0.3);
        for (int i = 0; i < boxes; i++) {
            double at = boxes == 1 ? -0.1 * length : (0.18 - 0.42 * i) * length;
            fill(graphics, CARGO.getFirst().body(), at, 0, 1.5, 0.5 * width, 0.2);
        }
    }

    /** @param y how far to the right of the middle its line of travel is */
    private static void paintTwoWheeler(GraphicsContext graphics, double length, double width, double y,
            Color frame, Color rider) {
        fill(graphics, frame, 0, y, length, 0.2, 0.2);
        fill(graphics, FRAME, 0.26 * length, y, 0.1, width, 0.1);
        fill(graphics, rider, -0.08 * length, y, 0.5, Math.min(width, 0.56), 0.3);
        fill(graphics, HELMET, -0.03 * length, y, 0.3, 0.3, 0.3);
    }

    /** A motorcycle with a covered sidecar on its right. */
    private static void paintTricycle(GraphicsContext graphics, double length, double width, Finish finish) {
        double sidecar = 0.62 * width;
        graphics.save();
        graphics.translate(-0.06 * length, (width - sidecar) / 2);
        paintBody(graphics, 0, 0.8 * length, sidecar, 0.4, finish);
        fill(graphics, DARK_GLASS, 0.3 * length, 0, 0.22, sidecar - 0.24, 0.1);
        graphics.restore();
        paintTwoWheeler(graphics, length, 0.36 * width, -0.31 * width, TYRE, RIDER);
    }

    private static void paintLights(GraphicsContext graphics, Vehicle vehicle, boolean detailed) {
        double rear = -vehicle.length() / 2 + 0.13;
        double front = vehicle.length() / 2 - 0.17;
        double width = vehicle.width();
        Color tail = vehicle.braking() ? BRAKE_LIGHT : TAIL_LIGHT;
        switch (vehicle.type()) {
            case MOTORCYCLE, BICYCLE -> fill(graphics, tail, rear, 0, 0.16, 0.2, 0.1);
            case TRICYCLE -> fill(graphics, tail, rear, -0.31 * width, 0.16, 0.2, 0.1);
            case TRADITIONAL_JEEPNEY -> {
                fillBothSides(graphics, tail, rear, width / 2 - 0.36, 0.2, 0.46, 0.12);
                if (detailed) fillBothSides(graphics, HEADLIGHT, front, 0.36 * width - 0.25, 0.18, 0.3, 0.14);
            }
            default -> {
                fillBothSides(graphics, tail, rear, width / 2 - 0.36, 0.2, 0.46, 0.12);
                if (detailed) fillBothSides(graphics, HEADLIGHT, front, width / 2 - 0.37, 0.18, 0.36, 0.14);
            }
        }
    }

    private static void fillBothSides(GraphicsContext graphics, Color color,
            double x, double y, double length, double width, double arc) {
        fill(graphics, color, x, -y, length, width, arc);
        fill(graphics, color, x, y, length, width, arc);
    }

    private static void fill(GraphicsContext graphics, Color color,
            double x, double y, double length, double width, double arc) {
        graphics.setFill(color);
        graphics.fillRoundRect(x - length / 2, y - width / 2, length, width, arc, arc);
    }
}
