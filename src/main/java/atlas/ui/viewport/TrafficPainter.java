package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Point;
import atlas.road.Turn;
import atlas.simulation.SignalAspect;
import atlas.simulation.SignalStatus;
import atlas.simulation.Vehicle;
import atlas.ui.viewport.SceneryPainter.Signal;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws a junction in use: the road, the cars on it, the scenery and the lit signals. The cars and the
 * signals are asked for at every redraw, so this holds no state of its own.
 */
public final class TrafficPainter implements ViewportPainter {
    /** The colours of one car. The roof is a little lighter than the bodywork. */
    private record Finish(Color edge, Color body, Color roof) {
        static Finish of(String web) {
            Color body = Color.web(web);
            return new Finish(body.interpolate(Color.BLACK, 0.4), body, body.interpolate(Color.WHITE, 0.07));
        }
    }

    private static final List<Finish> FINISHES = Stream.of("#2b2f34", "#24303d", "#3a3d41", "#3b2d2e", "#2c3832")
            .map(Finish::of).toList();
    private static final Color SHADOW = Color.gray(0, 0.24);
    private static final Color GLASS = Color.web("#cdd8dc");
    private static final Color SIDE_GLASS = Color.web("#a9b6bb");
    private static final Color HEADLIGHT = Color.web("#f1ecdc");
    private static final Color TAIL_LIGHT = Color.web("#7d2f2c");
    private static final Color BRAKE_LIGHT = Color.web("#ff4a3d");
    private static final Color BRAKE_GLOW = Color.web("#ff4a3d", 0.3);

    // Lengths are in metres unless they say pixels. As elsewhere, the light comes from the north-west.
    private static final double SHADOW_EAST = 0.18;
    private static final double SHADOW_SOUTH = 0.26;
    private static final double BODY_ARC = 1.1;
    private static final double BODY_EDGE = 0.08;
    /** Below this scale the smaller parts of a car would only blur. */
    private static final double MIN_DETAIL_PIXELS_PER_METRE = 4;

    /** The lamps of a signal in the order of its lenses: red is nearest to the junction. */
    private enum Lamp {
        RED(SignalAspect.RED, "#f0483c", "#4d3130"),
        YELLOW(SignalAspect.YELLOW, "#f7ba2f", "#4c442e"),
        GREEN(SignalAspect.GREEN, "#3ecb74", "#2d4437");

        final SignalAspect aspect;
        final Color lit;
        final Color glow;
        final Color unlit;

        Lamp(SignalAspect aspect, String lit, String unlit) {
            this.aspect = aspect;
            this.lit = Color.web(lit);
            glow = Color.web(lit, 0.32);
            this.unlit = Color.web(unlit);
        }
    }

    private static final double LAMP_RADIUS = 0.45;
    private static final double GLOW_RADIUS = 0.95;

    // An arrow lamp points to the driver's left. x is the direction of travel and y is to its right.
    private static final Color ARROW_LENS = Color.web("#1d1f20");
    private static final double[] ARROW_HEAD_X = {-0.28, 0, 0.28};
    private static final double[] ARROW_HEAD_Y = {-0.02, -0.38, -0.02};
    private static final double ARROW_STEM_WIDTH = 0.2;
    private static final double ARROW_STEM_FROM = -0.05;
    private static final double ARROW_STEM_LENGTH = 0.38;

    private record ApproachSignal(Approach approach, Signal signal) {}

    private final ViewportPainter road;
    private final ViewportPainter town;
    private final List<ApproachSignal> signals;
    /** For protected left turns. Empty at a junction without turns. */
    private final List<ApproachSignal> leftSignals;
    private final Supplier<List<Vehicle>> vehicles;
    private final Supplier<SignalStatus> status;

    /** A junction with one signal per approach, for all its traffic. */
    public TrafficPainter(IntersectionGeometry geometry,
            Supplier<List<Vehicle>> vehicles, Supplier<SignalStatus> status) {
        this(geometry, vehicles, status, false);
    }

    /** @param turns whether to mark the ways out of each lane and show left turns a signal of their own */
    public TrafficPainter(IntersectionGeometry geometry,
            Supplier<List<Vehicle>> vehicles, Supplier<SignalStatus> status, boolean turns) {
        this.vehicles = vehicles;
        this.status = status;
        var plainRoad = new RoadPainter(geometry);
        road = turns ? LaneArrowPainter.over(plainRoad, geometry) : plainRoad;
        // Between the road and the scenery, so that cars pass under the trees beside it.
        town = SceneryPainter.over(this::paintRoadAndCars, geometry);
        signals = Stream.of(Approach.values()).map(approach ->
                new ApproachSignal(approach, SceneryPainter.signal(geometry, approach))).toList();
        leftSignals = !turns ? List.of() : Stream.of(Approach.values()).map(approach ->
                new ApproachSignal(approach, SceneryPainter.turnSignal(geometry, approach))).toList();
    }

    @Override public void paint(GraphicsContext graphics, Camera camera) {
        town.paint(graphics, camera);
        useMetres(graphics, camera);
        SignalStatus now = status.get();
        for (ApproachSignal at : signals) paintLamps(graphics, at.signal(), leftSignals.isEmpty()
                ? now.aspect(at.approach()) : now.aspect(at.approach(), Turn.STRAIGHT));
        if (leftSignals.isEmpty()) return;
        SceneryPainter.paintSignals(graphics, leftSignals.stream().map(ApproachSignal::signal).toList(),
                camera.pixelsPerMetre() >= MIN_DETAIL_PIXELS_PER_METRE);
        for (ApproachSignal at : leftSignals)
            paintArrowLamps(graphics, at, now.aspect(at.approach(), Turn.LEFT));
    }

    private static void useMetres(GraphicsContext graphics, Camera camera) {
        graphics.translate(camera.screenX(0), camera.screenY(0));
        graphics.scale(camera.pixelsPerMetre(), camera.pixelsPerMetre());
    }

    private static void paintLamps(GraphicsContext graphics, Signal signal, SignalAspect aspect) {
        for (Lamp lamp : Lamp.values()) {
            Point lens = signal.lenses().get(lamp.ordinal());
            boolean lit = lamp.aspect == aspect;
            if (lit) fillCircle(graphics, lens, GLOW_RADIUS, lamp.glow);
            fillCircle(graphics, lens, LAMP_RADIUS, lit ? lamp.lit : lamp.unlit);
        }
    }

    private static void paintArrowLamps(GraphicsContext graphics, ApproachSignal at, SignalAspect aspect) {
        Point outward = at.approach().outward();
        double travel = Math.toDegrees(Math.atan2(-outward.y(), -outward.x()));
        for (Lamp lamp : Lamp.values()) {
            Point lens = at.signal().lenses().get(lamp.ordinal());
            boolean lit = lamp.aspect == aspect;
            if (lit) fillCircle(graphics, lens, GLOW_RADIUS, lamp.glow);
            fillCircle(graphics, lens, LAMP_RADIUS, ARROW_LENS);
            graphics.save();
            graphics.translate(lens.x(), lens.y());
            graphics.rotate(travel);
            graphics.setFill(lit ? lamp.lit : lamp.unlit);
            graphics.fillRect(-ARROW_STEM_WIDTH / 2, ARROW_STEM_FROM, ARROW_STEM_WIDTH, ARROW_STEM_LENGTH);
            graphics.fillPolygon(ARROW_HEAD_X, ARROW_HEAD_Y, ARROW_HEAD_X.length);
            graphics.restore();
        }
    }

    private static void fillCircle(GraphicsContext graphics, Point centre, double radius, Color color) {
        graphics.setFill(color);
        graphics.fillOval(centre.x() - radius, centre.y() - radius, 2 * radius, 2 * radius);
    }

    private void paintRoadAndCars(GraphicsContext graphics, Camera camera) {
        graphics.save();
        try {
            road.paint(graphics, camera);
        } finally {
            graphics.restore();
        }
        useMetres(graphics, camera);
        Point topLeft = camera.toWorld(0, 0);
        Point bottomRight = camera.toWorld(camera.width(), camera.height());
        List<Vehicle> shown = vehicles.get().stream()
                .filter(car -> shows(topLeft, bottomRight, car)).toList();
        for (Vehicle car : shown) paintShadow(graphics, car);
        boolean detailed = camera.pixelsPerMetre() >= MIN_DETAIL_PIXELS_PER_METRE;
        for (Vehicle car : shown) paintCar(graphics, car, detailed);
    }

    private static boolean shows(Point topLeft, Point bottomRight, Vehicle car) {
        double reach = car.length(); // more than half of it, to count the shadow and the lights
        return car.centre().x() + reach > topLeft.x() && car.centre().x() - reach < bottomRight.x()
                && car.centre().y() + reach > topLeft.y() && car.centre().y() - reach < bottomRight.y();
    }

    /** Puts the origin in the middle of the car, with +x towards its front and +y to its right. */
    private static void useCar(GraphicsContext graphics, Vehicle car, double shiftX, double shiftY) {
        graphics.translate(car.centre().x() + shiftX, car.centre().y() + shiftY);
        graphics.rotate(Math.toDegrees(Math.atan2(car.heading().y(), car.heading().x())));
    }

    private static void paintShadow(GraphicsContext graphics, Vehicle car) {
        graphics.save();
        useCar(graphics, car, SHADOW_EAST, SHADOW_SOUTH);
        fillCentred(graphics, SHADOW, 0, 0, car.length(), car.width(), BODY_ARC);
        graphics.restore();
    }

    private static void paintCar(GraphicsContext graphics, Vehicle car, boolean detailed) {
        double length = car.length();
        double width = car.width();
        Finish finish = FINISHES.get(car.variant() % FINISHES.size());
        graphics.save();
        useCar(graphics, car, 0, 0);
        if (car.braking())
            fillCentred(graphics, BRAKE_GLOW, -length / 2 - 0.15, 0, 0.9, width + 0.2, 0.8);
        fillCentred(graphics, finish.edge(), 0, 0, length, width, BODY_ARC);
        fillCentred(graphics, finish.body(), 0, 0,
                length - 2 * BODY_EDGE, width - 2 * BODY_EDGE, BODY_ARC - BODY_EDGE);

        // The windscreen is larger than the rear window and sits behind a long bonnet.
        fillCentred(graphics, GLASS, 0.155 * length, 0, 0.75, width - 0.32, 0.35);
        fillCentred(graphics, GLASS, -0.335 * length, 0, 0.42, width - 0.46, 0.25);
        if (detailed)
            for (int side : new int[] {-1, 1})
                fillCentred(graphics, SIDE_GLASS, -0.09 * length, side * (width / 2 - 0.2),
                        0.32 * length, 0.13, 0.1);
        fillCentred(graphics, finish.roof(), -0.09 * length, 0, 0.36 * length, width - 0.56, 0.35);

        for (int side : new int[] {-1, 1}) {
            fillCentred(graphics, car.braking() ? BRAKE_LIGHT : TAIL_LIGHT,
                    -length / 2 + 0.13, side * (width / 2 - 0.36), 0.2, 0.46, 0.12);
            if (detailed) fillCentred(graphics, HEADLIGHT,
                    length / 2 - 0.17, side * (width / 2 - 0.37), 0.18, 0.36, 0.14);
        }
        graphics.restore();
    }

    private static void fillCentred(GraphicsContext graphics, Color color,
            double x, double y, double length, double width, double arc) {
        graphics.setFill(color);
        graphics.fillRoundRect(x - length / 2, y - width / 2, length, width, arc, arc);
    }
}
