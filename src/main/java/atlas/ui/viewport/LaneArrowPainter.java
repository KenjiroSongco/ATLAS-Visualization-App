package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.IntersectionGeometry;
import atlas.road.Lane;
import atlas.road.Lane.Flow;
import atlas.road.Point;
import atlas.road.Turn;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Paints white arrows on the inbound lanes, showing which ways each lane may be used. */
final class LaneArrowPainter implements ViewportPainter {
    private static final Color MARKING = Color.web("#f4f4f1");

    /** Distances from the centre to the tails. The far ones show beside a short queue. */
    private static final double[] TAILS = {25, 44};

    // In metres, from the tail along the direction of travel (x) and to its right (y).
    private static final double STEM = 0.3;
    private static final double[] AHEAD_X = {2.8, 4.2, 2.8};
    private static final double[] AHEAD_Y = {-0.55, 0, 0.55};
    private static final double BRANCH_AT = 1;
    private static final double BRANCH = 0.85;
    private static final double[] SIDE_X = {0.6, 1.15, 1.7};
    private static final double[] SIDE_Y = {0.8, 1.45, 0.8};

    /** @param degrees the direction of travel, clockwise from east */
    private record Arrow(Point tail, double degrees, List<Turn> turns) {}

    private final List<Arrow> arrows = new ArrayList<>();

    LaneArrowPainter(IntersectionGeometry geometry) {
        for (Approach approach : Approach.values())
            for (int index = 0; index < geometry.inboundLanes(); index++) {
                int number = index;
                Lane lane = geometry.lane(approach, Flow.INBOUND, index);
                List<Turn> turns = Stream.of(Turn.values())
                        .filter(turn -> turn.allowedFrom(number, geometry.inboundLanes())).toList();
                double degrees = Math.toDegrees(Math.atan2(lane.heading().y(), lane.heading().x()));
                for (double tail : TAILS) arrows.add(new Arrow(lane.centreAt(tail), degrees, turns));
            }
    }

    /** Draws the arrows onto a road. Neither sees the other's changes to the graphics state. */
    static ViewportPainter over(ViewportPainter road, IntersectionGeometry geometry) {
        var arrows = new LaneArrowPainter(geometry);
        return (graphics, camera) -> {
            for (ViewportPainter painter : new ViewportPainter[] {road, arrows}) {
                graphics.save();
                try {
                    painter.paint(graphics, camera);
                } finally {
                    graphics.restore();
                }
            }
        };
    }

    @Override public void paint(GraphicsContext graphics, Camera camera) {
        graphics.translate(camera.screenX(0), camera.screenY(0));
        graphics.scale(camera.pixelsPerMetre(), camera.pixelsPerMetre());
        graphics.setFill(MARKING);
        for (Arrow arrow : arrows) {
            graphics.save();
            graphics.translate(arrow.tail().x(), arrow.tail().y());
            graphics.rotate(arrow.degrees());
            for (Turn turn : arrow.turns()) paint(graphics, turn);
            graphics.restore();
        }
    }

    private static void paint(GraphicsContext graphics, Turn turn) {
        if (turn == Turn.STRAIGHT) {
            graphics.fillRect(0, -STEM / 2, AHEAD_X[0], STEM);
            graphics.fillPolygon(AHEAD_X, AHEAD_Y, AHEAD_X.length);
            return;
        }
        int side = turn == Turn.RIGHT ? 1 : -1;
        graphics.fillRect(BRANCH_AT, side > 0 ? 0 : -BRANCH, STEM, BRANCH);
        double[] y = new double[SIDE_Y.length];
        for (int i = 0; i < y.length; i++) y[i] = side * SIDE_Y[i];
        graphics.fillPolygon(SIDE_X, y, y.length);
    }
}
