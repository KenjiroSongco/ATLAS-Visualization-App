package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.IntersectionGeometry.Corner;
import atlas.road.IntersectionGeometry.Rect;
import atlas.road.IntersectionGeometry.Segment;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws the static road seen from above: ground, sidewalks, curbs, asphalt and markings.
 *
 * <p>The asphalt is one fill of the whole viewport. The four blocks between the arms lie on top as
 * rounded rectangles that run past the viewport's edge, so the road has no pieces that could show a
 * seam. Everything is a plain rectangle or rounded rectangle in a solid color, grouped by color,
 * which the graphics card draws directly. Paths, gradients and effects would each need a
 * viewport-sized mask or texture on every redraw.
 */
public final class RoadPainter implements ViewportPainter {
    private static final Color ASPHALT = Color.web("#5f6366");
    private static final Color MARKING = Color.web("#f4f4f1");
    private static final Color CENTRE_LINE = Color.web("#ebe4ce");
    private static final Color GUTTER = Color.gray(0, 0.06);
    private static final Color GUTTER_EDGE = Color.gray(0, 0.12);
    private static final Color CURB_SHADOW = Color.gray(0, 0.28);
    private static final Color CURB_LIP = Color.web("#dfddd6");
    private static final Color CURB_BACK = Color.web("#a9a79f");
    private static final Color SIDEWALK = Color.web("#c9c7c0");
    private static final Color JOINT = Color.web("#b9b7af");
    private static final Color GROUND_EDGE = Color.web("#8f9a86");
    private static final Color GROUND = Color.web("#a3ae98");

    // All lengths are in metres unless they say pixels. The curb line is where the asphalt ends.
    // The gutter and the shadow lie on the road side of it, and every ..._FROM is a distance into
    // the block.
    private static final double GUTTER_WIDTH = 0.8;
    private static final double GUTTER_EDGE_WIDTH = 0.35;
    /** The light comes from the north-west, so curbs cast shadows to the south and east. */
    private static final double SHADOW_EAST = 0.2;
    private static final double SHADOW_SOUTH = 0.3;
    private static final double CURB_BACK_FROM = 0.3;
    private static final double SIDEWALK_FROM = 0.42;
    private static final double GROUND_EDGE_FROM = 4.6;
    private static final double GROUND_FROM = 4.75;
    /** The ground is further in than the curb's radius, so its corner gets a radius of its own. */
    private static final double GROUND_RADIUS = 1.2;

    private static final double JOINT_SPACING = 3;
    private static final double JOINT_WIDTH = 0.07;
    private static final double JOINT_MIN_PIXELS = 0.8;

    private static final double STOP_BAR_THICKNESS = 0.5;
    /** One zebra bar and one gap of the same width. Adjusted to fit a whole number on the road. */
    private static final double ZEBRA_PERIOD = 1.4;
    private static final double CENTRE_LINE_WIDTH = 0.2;
    private static final double LANE_LINE_WIDTH = 0.15;
    private static final double LINE_MIN_PIXELS = 1.5;
    private static final double DASH = 3;
    private static final double DASH_PERIOD = 6;
    private static final double FIRST_DASH_FROM_STOP_LINE = 2;

    /** Below this scale the dashes and joints would run together, and there could be very many. */
    private static final double MIN_DETAIL_PIXELS_PER_METRE = 1.5;

    /**
     * The land between two arms.
     *
     * @param x where the two curb lines would meet if the corner were square
     * @param east 1 if the block lies to the east of that point, or -1
     * @param south 1 if it lies to the south, or -1
     */
    private record Block(double x, double y, int east, int south, double radius) {
        static Block at(Corner corner) {
            int east = corner.centre().x() > 0 ? 1 : -1;
            int south = corner.centre().y() > 0 ? 1 : -1;
            return new Block(corner.centre().x() - east * corner.radius(),
                    corner.centre().y() - south * corner.radius(), east, south, corner.radius());
        }
    }

    /**
     * @param along the unit direction away from the centre
     * @param across the unit direction towards the inbound side
     * @param laneLines offsets of the lines between lanes in the same direction
     */
    private record Arm(ArmShape shape, Point along, Point across, List<Double> laneLines) {
        static Arm of(ArmShape shape) {
            Approach approach = shape.approach();
            return new Arm(shape, approach.pointAt(1, 0), approach.pointAt(0, 1), DoubleStream.concat(
                    IntStream.range(1, shape.inboundLanes()).mapToDouble(i -> i * shape.laneWidth()),
                    IntStream.range(1, shape.outboundLanes()).mapToDouble(i -> -i * shape.laneWidth()))
                    .boxed().toList());
        }
    }

    private final List<Block> blocks;
    private final List<Arm> arms;
    private final List<Rect> bars;
    /** How far blocks run past the viewport, which keeps their outer rounded corners out of sight. */
    private final double overhang;

    public RoadPainter(IntersectionGeometry geometry) {
        this(ArmShape.of(geometry));
    }

    /** A road whose arms may all be different. */
    public RoadPainter(RoadGeometry geometry) {
        this(ArmShape.of(geometry));
    }

    private RoadPainter(List<ArmShape> shapes) {
        blocks = shapes.stream().map(ArmShape::corner).map(Block::at).toList();
        arms = shapes.stream().map(Arm::of).toList();
        bars = shapes.stream().flatMap(shape -> Stream.concat(
                zebraBars(shape.crosswalk(), shape.approach()).stream(),
                Stream.of(stopBar(shape.stopLine(), shape.approach())))).toList();
        // The corner radius is the same everywhere.
        overhang = 2 * (blocks.getFirst().radius() + GUTTER_WIDTH);
    }

    static List<Rect> zebraBars(IntersectionGeometry geometry, Approach approach) {
        return zebraBars(geometry.crosswalk(approach), approach);
    }

    /** The bars of a crosswalk, long in the direction of travel, with half a gap at each curb. */
    private static List<Rect> zebraBars(Rect crosswalk, Approach approach) {
        boolean northSouth = approach.outward().x() == 0;
        double span = northSouth ? crosswalk.width() : crosswalk.height();
        int count = (int) Math.max(1, Math.round(span / ZEBRA_PERIOD));
        double period = span / count;
        List<Rect> bars = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double from = (i + 0.25) * period;
            double to = (i + 0.75) * period;
            bars.add(northSouth
                    ? new Rect(crosswalk.minX() + from, crosswalk.minY(), crosswalk.minX() + to, crosswalk.maxY())
                    : new Rect(crosswalk.minX(), crosswalk.minY() + from, crosswalk.maxX(), crosswalk.minY() + to));
        }
        return bars;
    }

    static Rect stopBar(IntersectionGeometry geometry, Approach approach) {
        return stopBar(geometry.stopLine(approach), approach);
    }

    /** The painted stop line. Its thickness is on the side where vehicles wait. */
    private static Rect stopBar(Segment line, Approach approach) {
        double endX = line.end().x() + approach.outward().x() * STOP_BAR_THICKNESS;
        double endY = line.end().y() + approach.outward().y() * STOP_BAR_THICKNESS;
        return new Rect(Math.min(line.start().x(), endX), Math.min(line.start().y(), endY),
                Math.max(line.start().x(), endX), Math.max(line.start().y(), endY));
    }

    @Override public void paint(GraphicsContext graphics, Camera camera) {
        graphics.setFill(ASPHALT);
        graphics.fillRect(0, 0, camera.width(), camera.height());

        // From here on, coordinates are metres.
        double scale = camera.pixelsPerMetre();
        Point topLeft = camera.toWorld(0, 0);
        Point bottomRight = camera.toWorld(camera.width(), camera.height());
        Rect view = new Rect(topLeft.x(), topLeft.y(), bottomRight.x(), bottomRight.y());
        graphics.translate(camera.screenX(0), camera.screenY(0));
        graphics.scale(scale, scale);

        paintMarkings(graphics, view, scale);
        // The gutter and the shadow are translucent and darken the ends of the markings too.
        fillBlocks(graphics, view, GUTTER, -GUTTER_WIDTH, 0, 0);
        fillBlocks(graphics, view, GUTTER_EDGE, -GUTTER_EDGE_WIDTH, 0, 0);
        fillBlocks(graphics, view, CURB_SHADOW, 0, SHADOW_EAST, SHADOW_SOUTH);
        fillBlocks(graphics, view, CURB_LIP, 0, 0, 0);
        fillBlocks(graphics, view, CURB_BACK, CURB_BACK_FROM, 0, 0);
        fillBlocks(graphics, view, SIDEWALK, SIDEWALK_FROM, 0, 0);
        if (scale >= MIN_DETAIL_PIXELS_PER_METRE) paintJoints(graphics, view, scale);
        fillBlocks(graphics, view, GROUND_EDGE, GROUND_EDGE_FROM, 0, 0);
        fillBlocks(graphics, view, GROUND, GROUND_FROM, 0, 0);
    }

    private void paintMarkings(GraphicsContext graphics, Rect view, double scale) {
        double halfCentreLine = Math.max(CENTRE_LINE_WIDTH, LINE_MIN_PIXELS / scale) / 2;
        graphics.setFill(CENTRE_LINE);
        for (Arm arm : arms)
            fill(graphics, arm, arm.shape().stopLineDistance(), farEdge(arm, view), -halfCentreLine, halfCentreLine);

        graphics.setFill(MARKING);
        for (Rect bar : bars) graphics.fillRect(bar.minX(), bar.minY(), bar.width(), bar.height());
        if (scale < MIN_DETAIL_PIXELS_PER_METRE) return;
        double halfLaneLine = Math.max(LANE_LINE_WIDTH, LINE_MIN_PIXELS / scale) / 2;
        for (Arm arm : arms) {
            double first = arm.shape().stopLineDistance() + FIRST_DASH_FROM_STOP_LINE;
            double end = farEdge(arm, view);
            double from = firstInView(arm, view, first, DASH_PERIOD);
            for (double offset : arm.laneLines())
                for (int i = 0; from + i * DASH_PERIOD < end; i++) {
                    double dash = from + i * DASH_PERIOD;
                    fill(graphics, arm, dash, dash + DASH, offset - halfLaneLine, offset + halfLaneLine);
                }
        }
    }

    /** The expansion joints: slabs along both sidewalks of each arm, starting beside the corner. */
    private void paintJoints(GraphicsContext graphics, Rect view, double scale) {
        double half = Math.max(JOINT_WIDTH, JOINT_MIN_PIXELS / scale) / 2;
        graphics.setFill(JOINT);
        for (Arm arm : arms) {
            ArmShape shape = arm.shape();
            paintJoints(graphics, arm, view, half, shape.rightCurb(), shape.inboundWidth(), 1);
            paintJoints(graphics, arm, view, half, shape.leftCurb(), shape.outboundWidth(), -1);
        }
    }

    private static void paintJoints(GraphicsContext graphics, Arm arm, Rect view, double half,
            double neighbourCurb, double curb, int side) {
        double first = neighbourCurb + GROUND_EDGE_FROM;
        double end = farEdge(arm, view);
        double inner = side * (curb + SIDEWALK_FROM);
        double outer = side * (curb + GROUND_EDGE_FROM);
        double middle = (inner + outer) / 2;
        fill(graphics, arm, first, end, middle - half, middle + half);
        double from = firstInView(arm, view, first, JOINT_SPACING);
        for (int i = 0; from + i * JOINT_SPACING < end; i++) {
            double joint = from + i * JOINT_SPACING;
            fill(graphics, arm, joint - half, joint + half, inner, outer);
        }
    }

    /** How far along an arm the viewport reaches. Negative if the arm points away from the view. */
    private static double farEdge(Arm arm, Rect view) {
        return Math.max(along(arm, view.minX(), view.minY()), along(arm, view.maxX(), view.maxY()));
    }

    /** The last repeat at or before the near edge of the view, so nothing is drawn far outside it. */
    private static double firstInView(Arm arm, Rect view, double first, double period) {
        double nearEdge = Math.min(along(arm, view.minX(), view.minY()), along(arm, view.maxX(), view.maxY()));
        return first + Math.max(0, Math.floor((nearEdge - first) / period)) * period;
    }

    private static double along(Arm arm, double x, double y) {
        return arm.along().x() * x + arm.along().y() * y;
    }

    /** Fills part of an arm, given by distances from the centre and offsets towards the inbound side. */
    private static void fill(GraphicsContext graphics, Arm arm,
            double near, double far, double left, double right) {
        if (far <= near) return;
        double x0 = arm.along().x() * near + arm.across().x() * left;
        double y0 = arm.along().y() * near + arm.across().y() * left;
        double x1 = arm.along().x() * far + arm.across().x() * right;
        double y1 = arm.along().y() * far + arm.across().y() * right;
        graphics.fillRect(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0));
    }

    /**
     * Fills all four blocks out to the viewport's edges.
     *
     * @param inset distance from the curb line into the block, or onto the road if negative. The
     *     corner radius changes with it, so the layers stay parallel around the curve.
     */
    private void fillBlocks(GraphicsContext graphics, Rect view, Color color,
            double inset, double shiftX, double shiftY) {
        graphics.setFill(color);
        for (Block block : blocks) {
            double x0 = block.x() + block.east() * inset + shiftX;
            double y0 = block.y() + block.south() * inset + shiftY;
            double x1 = block.east() > 0
                    ? Math.max(x0, view.maxX()) + overhang : Math.min(x0, view.minX()) - overhang;
            double y1 = block.south() > 0
                    ? Math.max(y0, view.maxY()) + overhang : Math.min(y0, view.minY()) - overhang;
            double radius = Math.max(block.radius() - inset, Math.min(block.radius(), GROUND_RADIUS));
            graphics.fillRoundRect(Math.min(x0, x1), Math.min(y0, y1),
                    Math.abs(x1 - x0), Math.abs(y1 - y0), 2 * radius, 2 * radius);
        }
    }
}
