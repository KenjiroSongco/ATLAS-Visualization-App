package atlas.ui.viewport;

import atlas.road.Approach;
import atlas.road.ConnectionPath;
import atlas.road.Point;
import atlas.road.RoadGeometry;
import atlas.road.RoadLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws an edited road without traffic, in the style of the demonstrations: the road, the arrows of its
 * lanes, the scenery and unlit signals. It also works while the road has problems.
 */
public final class RoadPreviewPainter implements ViewportPainter {
    /** Half of what a fitted view shows of the demonstrations' road. */
    private static final double USUAL_REACH = 30;
    /** Enough for the first arrow in each lane. */
    private static final double REACH_PAST_STOP_LINE = 12;

    private static final Color GUIDE = Color.web("#f4f4f1", 0.75);
    private static final double GUIDE_WIDTH = 0.2;
    private static final double GUIDE_MIN_PIXELS = 1.5;
    private static final double GUIDE_DASH = 0.9;
    private static final double GUIDE_POINT_SPACING = 0.5;

    private final List<ViewportPainter> layers = new ArrayList<>();
    /** How many times more metres than usual a fitted view shows. */
    private final double reach;

    /** @param marked the arm whose connections are shown as dashed guide lines, or null for none */
    public RoadPreviewPainter(RoadLayout road, Approach marked) {
        var geometry = new RoadGeometry(road);
        reach = reach(geometry);
        layers.add(new RoadPainter(geometry));
        layers.add(new LaneArrowPainter(geometry));
        if (marked != null) {
            List<ConnectionPath> guides = geometry.paths().stream()
                    .filter(path -> path.connection().movement().approach() == marked).toList();
            layers.add((graphics, camera) -> paintGuides(graphics, camera, guides));
        }
        layers.add(new SceneryPainter(geometry));
    }

    static double reach(RoadGeometry geometry) {
        double furthest = Stream.of(Approach.values())
                .mapToDouble(approach -> geometry.arm(approach).stopLineDistance()).max().orElseThrow();
        return Math.max(1, (furthest + REACH_PAST_STOP_LINE) / USUAL_REACH);
    }

    /**
     * The camera that the road is drawn with. A wide road is shown smaller, so that a fitted view has all
     * of its stop lines and arrows. Zooming and panning work as usual, as everything shrinks alike.
     */
    public Camera camera(Camera view) {
        return camera(view, reach);
    }

    /** Traffic on the same road is drawn with the same camera, so that nothing moves when it starts. */
    static Camera camera(Camera view, double reach) {
        return new Camera(view.width(), view.height(),
                new Point(view.centre().x() * reach, view.centre().y() * reach), view.pixelsPerMetre() / reach);
    }

    @Override public void paint(GraphicsContext graphics, Camera view) {
        Camera camera = camera(view);
        for (ViewportPainter layer : layers) {
            graphics.save();
            try {
                layer.paint(graphics, camera);
            } finally {
                graphics.restore();
            }
        }
    }

    private static void paintGuides(GraphicsContext graphics, Camera camera, List<ConnectionPath> guides) {
        double scale = camera.pixelsPerMetre();
        graphics.translate(camera.screenX(0), camera.screenY(0));
        graphics.scale(scale, scale);
        graphics.setStroke(GUIDE);
        graphics.setLineWidth(Math.max(GUIDE_WIDTH, GUIDE_MIN_PIXELS / scale));
        graphics.setLineDashes(GUIDE_DASH, GUIDE_DASH);
        for (ConnectionPath path : guides) {
            double from = path.stopLinePosition();
            double length = path.clearPosition() - from;
            int count = (int) Math.ceil(length / GUIDE_POINT_SPACING) + 1;
            double[] x = new double[count];
            double[] y = new double[count];
            for (int i = 0; i < count; i++) {
                Point point = path.pointAt(from + length * i / (count - 1));
                x[i] = point.x();
                y[i] = point.y();
            }
            graphics.strokePolyline(x, y, count);
        }
    }
}
