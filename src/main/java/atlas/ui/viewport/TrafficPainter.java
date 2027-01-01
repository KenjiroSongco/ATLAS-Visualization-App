package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Movement;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import atlas.road.Turn;
import atlas.simulation.RoadScenario;
import atlas.simulation.SignalAspect;
import atlas.simulation.SignalGroup;
import atlas.simulation.SignalStatus;
import atlas.simulation.Vehicle;
import atlas.ui.viewport.SceneryPainter.Signal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws a junction in use: the road, the vehicles on it, the scenery and the lit signals. The vehicles and
 * the signals are asked for at every redraw, so this holds no state of its own.
 */
public final class TrafficPainter implements ViewportPainter {
    // Lengths are in metres unless they say pixels.
    /** Below this scale the smaller parts of a vehicle would only blur. */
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

    /** @param turn whose aspect the signal shows, or null for all traffic of the approach alike */
    private record ApproachSignal(Approach approach, Turn turn, Signal signal) {
        SignalAspect aspect(SignalStatus status) {
            return turn == null ? status.aspect(approach) : status.aspect(approach, turn);
        }
    }

    private final ViewportPainter road;
    private final ViewportPainter town;
    /** How many times more metres than usual a fitted view shows. */
    private final double reach;
    private final List<ApproachSignal> signals;
    /** For turns with a phase of their own. Empty at a junction without them. */
    private final List<ApproachSignal> arrowSignals;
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
        reach = 1;
        var plainRoad = new RoadPainter(geometry);
        road = turns ? LaneArrowPainter.over(plainRoad, geometry) : plainRoad;
        // Between the road and the scenery, so that cars pass under the trees beside it.
        town = SceneryPainter.over(this::paintRoadAndVehicles, geometry);
        signals = Stream.of(Approach.values()).map(approach -> new ApproachSignal(approach,
                turns ? Turn.STRAIGHT : null, SceneryPainter.signal(geometry, approach))).toList();
        arrowSignals = !turns ? List.of() : Stream.of(Approach.values()).map(approach -> new ApproachSignal(
                approach, Turn.LEFT, SceneryPainter.turnSignal(geometry, approach))).toList();
    }

    /**
     * The road of a scenario, placed exactly as {@link RoadPreviewPainter} does. The round signal of an arm
     * is for those going straight on, or for its first permitted turn if nobody may. Every other turn that
     * is released at another time has an arrow signal of its own.
     */
    public TrafficPainter(RoadScenario scenario, Supplier<List<Vehicle>> vehicles, Supplier<SignalStatus> status) {
        this.vehicles = vehicles;
        this.status = status;
        var geometry = new RoadGeometry(scenario.road());
        reach = RoadPreviewPainter.reach(geometry);
        road = LaneArrowPainter.over(new RoadPainter(geometry), new LaneArrowPainter(geometry));
        town = SceneryPainter.over(this::paintRoadAndVehicles, new SceneryPainter(geometry));
        signals = new ArrayList<>();
        arrowSignals = new ArrayList<>();
        for (Approach approach : Approach.values()) {
            List<Turn> turns = RoadScenario.movements(scenario.road()).stream()
                    .filter(movement -> movement.approach() == approach).map(Movement::turn).toList();
            Turn main = turns.contains(Turn.STRAIGHT) ? Turn.STRAIGHT : turns.getFirst();
            signals.add(new ApproachSignal(approach, main, SceneryPainter.signal(geometry, approach, 0)));
            int place = 1;
            for (Turn turn : turns)
                if (!phase(scenario, approach, turn).equals(phase(scenario, approach, main)))
                    arrowSignals.add(new ApproachSignal(approach, turn,
                            SceneryPainter.signal(geometry, approach, place++)));
        }
    }

    private static SignalGroup phase(RoadScenario scenario, Approach approach, Turn turn) {
        var movement = new Movement(approach, turn);
        return scenario.phases().stream().filter(phase -> phase.serves(movement)).findFirst().orElseThrow();
    }

    /** How many times more metres than usual a fitted view shows, which is more than 1 on a wide road. */
    public double reach() {
        return reach;
    }

    /** The camera that the junction is drawn with, in metres of its road. */
    public Camera camera(Camera view) {
        return reach == 1 ? view : RoadPreviewPainter.camera(view, reach);
    }

    @Override public void paint(GraphicsContext graphics, Camera view) {
        Camera camera = camera(view);
        town.paint(graphics, camera);
        useMetres(graphics, camera);
        SignalStatus now = status.get();
        for (ApproachSignal at : signals) paintLamps(graphics, at.signal(), at.aspect(now));
        if (arrowSignals.isEmpty()) return;
        SceneryPainter.paintSignals(graphics, arrowSignals.stream().map(ApproachSignal::signal).toList(),
                camera.pixelsPerMetre() >= MIN_DETAIL_PIXELS_PER_METRE);
        for (ApproachSignal at : arrowSignals) paintArrowLamps(graphics, at, at.aspect(now));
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
            if (at.turn() == Turn.RIGHT) graphics.scale(1, -1);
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

    private void paintRoadAndVehicles(GraphicsContext graphics, Camera camera) {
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
                .filter(vehicle -> shows(topLeft, bottomRight, vehicle)).toList();
        for (Vehicle vehicle : shown) VehiclePainter.paintShadow(graphics, vehicle);
        boolean detailed = camera.pixelsPerMetre() >= MIN_DETAIL_PIXELS_PER_METRE;
        for (Vehicle vehicle : shown) VehiclePainter.paint(graphics, vehicle, detailed);
    }

    private static boolean shows(Point topLeft, Point bottomRight, Vehicle vehicle) {
        double reach = vehicle.length(); // more than half of it, to count the shadow and the lights
        return vehicle.centre().x() + reach > topLeft.x() && vehicle.centre().x() - reach < bottomRight.x()
                && vehicle.centre().y() + reach > topLeft.y() && vehicle.centre().y() - reach < bottomRight.y();
    }
}
