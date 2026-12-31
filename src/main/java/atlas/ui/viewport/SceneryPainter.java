package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws what stands beside the road: roofs and trees on the four blocks, and one unlit signal
 * housing per approach. None of it changes over time or stands for data.
 *
 * <p>The scenery is laid out once, in metres. Painting picks what is in view and fills plain
 * rectangles and circles in solid colors, for the reason given in {@link RoadPainter}.
 */
public final class SceneryPainter implements ViewportPainter {
    private static final Color SHADOW = Color.gray(0, 0.16);
    private static final Color ROOF_EDGE = Color.web("#bab7ac");
    private static final Color PARAPET = Color.web("#efede6");
    private static final Color ROOF = Color.web("#e2dfd6");
    private static final Color PARAPET_SHADOW = Color.gray(0, 0.08);
    private static final Color ROOF_UNIT = Color.web("#cbc8be");
    private static final Color SKYLIGHT = Color.web("#bcc4c5");
    private static final Color CANOPY_EDGE = Color.web("#64745b");
    private static final Color CANOPY = Color.web("#75876a");
    private static final Color CANOPY_LIGHT = Color.web("#869879");
    private static final Color HOUSING_EDGE = Color.web("#222425");
    private static final Color HOUSING = Color.web("#363839");
    private static final Color LENS = Color.web("#7c7f81");

    // All lengths are in metres unless they say pixels. As in RoadPainter, the light comes from the
    // north-west, so every shadow falls to the south and east.
    private static final double ROOF_SHADOW_EAST = 0.6;
    private static final double ROOF_SHADOW_SOUTH = 0.8;
    private static final double TREE_SHADOW_EAST = 0.35;
    private static final double TREE_SHADOW_SOUTH = 0.45;
    private static final double SIGNAL_SHADOW = 0.25;

    private static final double ROOF_ARC = 0.8;
    private static final double PARAPET_FROM = 0.15;
    private static final double ROOF_FROM = 0.6;
    private static final double PARAPET_SHADOW_WIDTH = 0.3;

    private static final int LENSES = 3;
    private static final double HOUSING_LENGTH = 3.3;
    private static final double HOUSING_WIDTH = 1.6;
    /** Between the curb line and the housing. The rest of the sidewalk stays free for walking. */
    private static final double HOUSING_FROM_CURB = 0.9;
    private static final double SIGNAL_GAP = 0.25;
    private static final double HOUSING_ARC = 0.6;
    private static final double HOUSING_EDGE_WIDTH = 0.12;
    private static final double LENS_SPACING = 1.05;
    private static final double LENS_RADIUS = 0.36;
    private static final double LENS_RIM_RADIUS = 0.45;

    /** Side of the square of land one plot takes. Plots repeat at this distance in long views. */
    private static final double PLOT = 24;
    /** Below this scale plots are not repeated, as there could be very many tiny ones. */
    private static final double MIN_REPEAT_PIXELS_PER_METRE = 1.5;
    /** Below this scale roof details, leaf highlights and lens rims would only blur. */
    private static final double MIN_DETAIL_PIXELS_PER_METRE = 4;

    record Tree(Point centre, double radius) {}

    /** Some roofs and trees. */
    record Plot(List<Rect> roofs, List<Tree> trees) {}

    /** A signal seen from above, lying along the curb, with its lenses in a row. */
    record Signal(Rect housing, List<Point> lenses) {}

    /**
     * The first plot of each block, clockwise from the north-west, as distances from the two curb
     * lines into the block. The first 5 m are left to the sidewalk, and the last metre to a gap.
     */
    private static final List<Plot> PLOTS = List.of(
            new Plot(List.of(new Rect(13.5, 7, 22, 18)),
                    List.of(tree(7.6, 15.5, 1.9), tree(10.2, 17.8, 2.1), tree(7.4, 19.3, 1.7))),
            new Plot(List.of(new Rect(7, 13.8, 19, 22)),
                    List.of(tree(15.5, 7.6, 1.8), tree(18.4, 9.2, 2.1))),
            new Plot(List.of(new Rect(14, 13.5, 22, 22)),
                    List.of(tree(7.8, 15, 2), tree(8.2, 18.6, 1.7), tree(15.8, 7.7, 1.8), tree(19, 8.4, 2))),
            new Plot(List.of(new Rect(13.5, 7, 22, 14.5)),
                    List.of(tree(8, 16.8, 2), tree(11, 19, 2.1), tree(14.6, 18.6, 1.8))));

    private static Tree tree(double x, double y, double radius) {
        return new Tree(new Point(x, y), radius);
    }

    /**
     * The land between two arms.
     *
     * @param x where the two curb lines would meet if the corner were square
     * @param east 1 if the block lies to the east of that point, or -1
     * @param south 1 if it lies to the south, or -1
     * @param plots what stands in the plot at the corner, then in the repeats, in world positions as
     *     if each were at the corner
     */
    private record Block(double x, double y, int east, int south, List<Plot> plots) {
        static Block at(Corner corner, int index) {
            int east = corner.centre().x() > 0 ? 1 : -1;
            int south = corner.centre().y() > 0 ? 1 : -1;
            double x = corner.centre().x() - east * corner.radius();
            double y = corner.centre().y() - south * corner.radius();
            return new Block(x, y, east, south, IntStream.range(0, PLOTS.size())
                    .mapToObj(i -> PLOTS.get((index + i) % PLOTS.size()))
                    .map(plot -> placed(plot, x, y, east, south)).toList());
        }

        private static Plot placed(Plot plot, double x, double y, int east, int south) {
            return new Plot(
                    plot.roofs().stream().map(roof -> between(
                            new Point(x + east * roof.minX(), y + south * roof.minY()),
                            new Point(x + east * roof.maxX(), y + south * roof.maxY()))).toList(),
                    plot.trees().stream().map(tree -> tree(x + east * tree.centre().x(),
                            y + south * tree.centre().y(), tree.radius())).toList());
        }
    }

    private final List<Block> blocks;
    private final List<Signal> signals;

    public SceneryPainter(IntersectionGeometry geometry) {
        this(ArmShape.of(geometry));
    }

    /** The surroundings of a road whose arms may all be different. */
    public SceneryPainter(RoadGeometry geometry) {
        this(ArmShape.of(geometry));
    }

    private SceneryPainter(List<ArmShape> shapes) {
        blocks = IntStream.range(0, shapes.size())
                .mapToObj(i -> Block.at(shapes.get(i).corner(), i)).toList();
        signals = shapes.stream().map(shape -> signal(shape.approach(), shape.stopLineDistance(),
                shape.inboundWidth() + HOUSING_FROM_CURB)).toList();
    }

    /** Draws the scenery over a background. Neither sees the other's changes to the graphics state. */
    public static ViewportPainter over(ViewportPainter background, IntersectionGeometry geometry) {
        return over(background, new SceneryPainter(geometry));
    }

    static ViewportPainter over(ViewportPainter background, SceneryPainter scenery) {
        return (graphics, camera) -> {
            paintIsolated(background, graphics, camera);
            paintIsolated(scenery, graphics, camera);
        };
    }

    private static void paintIsolated(ViewportPainter painter, GraphicsContext graphics, Camera camera) {
        graphics.save();
        try {
            painter.paint(graphics, camera);
        } finally {
            graphics.restore();
        }
    }

    /** The signal beside an approach's stop line, on the sidewalk to the right of arriving traffic. */
    static Signal signal(IntersectionGeometry geometry, Approach approach) {
        return signal(approach, geometry.stopLineDistance(), geometry.inboundWidth() + HOUSING_FROM_CURB);
    }

    /** A second signal of the same shape right behind the first, for turns that have their own phase. */
    static Signal turnSignal(IntersectionGeometry geometry, Approach approach) {
        return signal(approach, geometry.stopLineDistance(),
                geometry.inboundWidth() + HOUSING_FROM_CURB + HOUSING_WIDTH + SIGNAL_GAP);
    }

    /**
     * One of several signals side by side at the stop line of an arm.
     *
     * @param place 0 for the one beside the curb, which this painter draws, and more for those behind it
     */
    static Signal signal(RoadGeometry geometry, Approach approach, int place) {
        RoadGeometry.Arm arm = geometry.arm(approach);
        return signal(approach, arm.stopLineDistance(),
                arm.inboundWidth() + HOUSING_FROM_CURB + place * (HOUSING_WIDTH + SIGNAL_GAP));
    }

    /**
     * @param near distance from the centre to the near end of the housing
     * @param left offset of its side that faces the road
     */
    private static Signal signal(Approach approach, double near, double left) {
        Rect housing = between(approach.pointAt(near, left),
                approach.pointAt(near + HOUSING_LENGTH, left + HOUSING_WIDTH));
        double firstLens = near + (HOUSING_LENGTH - (LENSES - 1) * LENS_SPACING) / 2;
        return new Signal(housing, IntStream.range(0, LENSES).mapToObj(i ->
                approach.pointAt(firstLens + i * LENS_SPACING, left + HOUSING_WIDTH / 2)).toList());
    }

    private static Rect between(Point a, Point b) {
        return new Rect(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()),
                Math.max(a.x(), b.x()), Math.max(a.y(), b.y()));
    }

    /** The roofs and trees that show in part of the world, counting their shadows. */
    Plot inView(Rect view, double scale) {
        var visible = new Plot(new ArrayList<>(), new ArrayList<>());
        for (Block block : blocks) {
            boolean east = block.east() > 0;
            boolean south = block.south() > 0;
            // The view's near and far edges, as distances from the curb lines into the block.
            double nearX = east ? view.minX() - block.x() : block.x() - view.maxX();
            double farX = east ? view.maxX() - block.x() : block.x() - view.minX();
            double nearY = south ? view.minY() - block.y() : block.y() - view.maxY();
            double farY = south ? view.maxY() - block.y() : block.y() - view.minY();
            for (int i = firstPlot(nearX); i <= lastPlot(farX, scale); i++)
                for (int j = firstPlot(nearY); j <= lastPlot(farY, scale); j++)
                    addVisible(visible, view, block.plots().get((i + j) % block.plots().size()),
                            block.east() * i * PLOT, block.south() * j * PLOT);
        }
        return visible;
    }

    private static int firstPlot(double near) {
        return (int) Math.max(0, Math.floor(near / PLOT));
    }

    private static int lastPlot(double far, double scale) {
        int last = (int) Math.floor(far / PLOT);
        return scale >= MIN_REPEAT_PIXELS_PER_METRE ? last : Math.min(last, 0);
    }

    private static void addVisible(Plot visible, Rect view, Plot plot, double shiftX, double shiftY) {
        for (Rect roof : plot.roofs()) {
            Rect shifted = new Rect(roof.minX() + shiftX, roof.minY() + shiftY,
                    roof.maxX() + shiftX, roof.maxY() + shiftY);
            if (shows(view, shifted, ROOF_SHADOW_EAST, ROOF_SHADOW_SOUTH)) visible.roofs().add(shifted);
        }
        for (Tree tree : plot.trees()) {
            double x = tree.centre().x() + shiftX;
            double y = tree.centre().y() + shiftY;
            double radius = tree.radius();
            if (shows(view, new Rect(x - radius, y - radius, x + radius, y + radius),
                    TREE_SHADOW_EAST, TREE_SHADOW_SOUTH)) visible.trees().add(tree(x, y, radius));
        }
    }

    private static boolean shows(Rect view, Rect area, double shadowEast, double shadowSouth) {
        return area.minX() < view.maxX() && area.maxX() + shadowEast > view.minX()
                && area.minY() < view.maxY() && area.maxY() + shadowSouth > view.minY();
    }

    @Override public void paint(GraphicsContext graphics, Camera camera) {
        double scale = camera.pixelsPerMetre();
        Rect view = between(camera.toWorld(0, 0), camera.toWorld(camera.width(), camera.height()));
        boolean detailed = scale >= MIN_DETAIL_PIXELS_PER_METRE;
        // From here on, coordinates are metres.
        graphics.translate(camera.screenX(0), camera.screenY(0));
        graphics.scale(scale, scale);

        Plot visible = inView(view, scale);
        paintRoofs(graphics, visible.roofs(), detailed);
        paintTrees(graphics, visible.trees(), detailed);
        paintSignals(graphics, signals.stream().filter(signal ->
                shows(view, signal.housing(), SIGNAL_SHADOW, SIGNAL_SHADOW)).toList(), detailed);
    }

    private static void paintRoofs(GraphicsContext graphics, List<Rect> roofs, boolean detailed) {
        graphics.setFill(SHADOW);
        for (Rect roof : roofs)
            fillRounded(graphics, roof, 0, ROOF_SHADOW_EAST, ROOF_SHADOW_SOUTH, ROOF_ARC);
        graphics.setFill(ROOF_EDGE);
        for (Rect roof : roofs) fillRounded(graphics, roof, 0, 0, 0, ROOF_ARC);
        graphics.setFill(PARAPET);
        for (Rect roof : roofs) fillRounded(graphics, roof, PARAPET_FROM, 0, 0, ROOF_ARC);
        graphics.setFill(ROOF);
        for (Rect roof : roofs)
            graphics.fillRect(roof.minX() + ROOF_FROM, roof.minY() + ROOF_FROM,
                    roof.width() - 2 * ROOF_FROM, roof.height() - 2 * ROOF_FROM);
        if (!detailed) return;

        // The raised edge on the lit sides shades the roof inside it.
        graphics.setFill(PARAPET_SHADOW);
        for (Rect roof : roofs) {
            double x = roof.minX() + ROOF_FROM;
            double y = roof.minY() + ROOF_FROM;
            graphics.fillRect(x, y, roof.width() - 2 * ROOF_FROM, PARAPET_SHADOW_WIDTH);
            graphics.fillRect(x, y + PARAPET_SHADOW_WIDTH, PARAPET_SHADOW_WIDTH,
                    roof.height() - 2 * ROOF_FROM - PARAPET_SHADOW_WIDTH);
            graphics.fillRect(unitX(roof) + 0.25, unitY(roof) + 0.3, 1.8, 1.3);
        }
        graphics.setFill(ROOF_UNIT);
        for (Rect roof : roofs) graphics.fillRect(unitX(roof), unitY(roof), 1.8, 1.3);
        graphics.setFill(SKYLIGHT);
        for (Rect roof : roofs)
            graphics.fillRect(roof.minX() + 0.2 * roof.width(), roof.minY() + 0.6 * roof.height(), 1.2, 2);
    }

    private static double unitX(Rect roof) {
        return roof.minX() + 0.6 * roof.width();
    }

    private static double unitY(Rect roof) {
        return roof.minY() + 0.25 * roof.height();
    }

    private static void paintTrees(GraphicsContext graphics, List<Tree> trees, boolean detailed) {
        graphics.setFill(SHADOW);
        for (Tree tree : trees)
            fillCircle(graphics, tree.centre().x() + TREE_SHADOW_EAST,
                    tree.centre().y() + TREE_SHADOW_SOUTH, tree.radius());
        // Each tree is finished before the next, so that canopies in a cluster overlap cleanly.
        for (Tree tree : trees) {
            graphics.setFill(CANOPY_EDGE);
            fillLeaves(graphics, tree, 0, 0, 1);
            graphics.setFill(CANOPY);
            fillLeaves(graphics, tree, -0.06, -0.06, 0.88);
            if (!detailed) continue;
            graphics.setFill(CANOPY_LIGHT);
            fillLeaves(graphics, tree, -0.30, -0.34, 0.36);
            fillLeaves(graphics, tree, 0.32, -0.36, 0.22);
            fillLeaves(graphics, tree, -0.42, 0.24, 0.20);
        }
    }

    /** Fills a circle inside a canopy. The position and the size are fractions of the tree's radius. */
    private static void fillLeaves(GraphicsContext graphics, Tree tree, double x, double y, double size) {
        double radius = tree.radius();
        fillCircle(graphics, tree.centre().x() + x * radius, tree.centre().y() + y * radius, size * radius);
    }

    /** Expects a graphics state in which coordinates are metres. */
    static void paintSignals(GraphicsContext graphics, List<Signal> shown, boolean detailed) {
        graphics.setFill(SHADOW);
        for (Signal signal : shown)
            fillRounded(graphics, signal.housing(), 0, SIGNAL_SHADOW, SIGNAL_SHADOW, HOUSING_ARC);
        graphics.setFill(HOUSING_EDGE);
        for (Signal signal : shown) fillRounded(graphics, signal.housing(), 0, 0, 0, HOUSING_ARC);
        if (detailed) {
            graphics.setFill(HOUSING);
            for (Signal signal : shown)
                fillRounded(graphics, signal.housing(), HOUSING_EDGE_WIDTH, 0, 0, HOUSING_ARC);
            graphics.setFill(HOUSING_EDGE);
            fillLenses(graphics, shown, LENS_RIM_RADIUS);
        }
        graphics.setFill(LENS);
        fillLenses(graphics, shown, LENS_RADIUS);
    }

    private static void fillLenses(GraphicsContext graphics, List<Signal> shown, double radius) {
        for (Signal signal : shown)
            for (Point lens : signal.lenses()) fillCircle(graphics, lens.x(), lens.y(), radius);
    }

    private static void fillRounded(GraphicsContext graphics, Rect rect,
            double inset, double shiftX, double shiftY, double arc) {
        graphics.fillRoundRect(rect.minX() + inset + shiftX, rect.minY() + inset + shiftY,
                rect.width() - 2 * inset, rect.height() - 2 * inset, arc, arc);
    }

    private static void fillCircle(GraphicsContext graphics, double x, double y, double radius) {
        graphics.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
    }
}
