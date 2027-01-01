package atlas.ui.viewport;

import atlas.road.Point;
import atlas.simulation.Vehicle;
import java.util.List;
import java.util.function.UnaryOperator;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

/**
 * Marks drawn over the traffic: a distance grid, slow vehicles, the bounds of all vehicles and the one that
 * is selected. Lines are as wide at every zoom. The viewport has no overlay at all while nothing is marked.
 */
public final class WorkspaceOverlay implements ViewportPainter {
    private static final Color GRID = Color.web("#12324f", 0.22);
    private static final Color AXIS = Color.web("#12324f", 0.55);
    private static final Color SLOW = Color.web("#f5a623");
    private static final Color STOPPED = Color.web("#e5392d");
    private static final Color BOUNDS = Color.web("#20d0f0");
    private static final Color SELECTED = Color.web("#1f5fbf");
    private static final Color LEGEND = Color.gray(1, 0.88);
    private static final Color TEXT = Color.web("#1c1c1c");

    private static final double SLOW_MARGIN_METRES = 0.25;
    private static final double SELECTED_MARGIN_METRES = 0.5;
    private static final double FINE_GRID_FROM_PIXELS_PER_METRE = 16;
    /** Lines closer together than this would only be a grey area. */
    private static final double MIN_GRID_PIXELS = 8;

    private static final double LEGEND_WIDTH = 172;
    private static final double LEGEND_ROW = 20;
    private static final double LEGEND_MARGIN = 12;
    /** Leaves room for the longest text beside it. */
    private static final double MAX_SCALE_PIXELS = 72;
    private static final double[] SCALE_METRES = {0.1, 0.2, 0.5, 1, 2, 5, 10, 20};

    private boolean grid;
    private boolean slow;
    private boolean bounds;
    private UnaryOperator<Camera> road = UnaryOperator.identity();
    private List<Vehicle> vehicles = List.of();
    private Vehicle selected;

    public void setGrid(boolean shown) {
        grid = shown;
    }

    public void setSlow(boolean shown) {
        slow = shown;
    }

    public void setBounds(boolean shown) {
        bounds = shown;
    }

    /** @param camera turns the camera of the viewport into the one that the road is drawn with */
    public void setRoad(UnaryOperator<Camera> camera) {
        road = camera;
    }

    /** Whether it needs to know all vehicles, and not only the selected one. */
    public boolean marksVehicles() {
        return slow || bounds;
    }

    public boolean isEmpty() {
        return !grid && !marksVehicles() && selected == null;
    }

    /** @param selected one of them, or null */
    public void show(List<Vehicle> vehicles, Vehicle selected) {
        this.vehicles = vehicles;
        this.selected = selected;
    }

    @Override public void paint(GraphicsContext graphics, Camera view) {
        Camera camera = road.apply(view);
        if (grid) paintGrid(graphics, camera);
        if (slow) for (Vehicle vehicle : vehicles) if (vehicle.slow()) paintSlow(graphics, camera, vehicle);
        if (bounds) for (Vehicle vehicle : vehicles) paintBounds(graphics, camera, vehicle);
        if (selected != null) {
            graphics.setLineDashes();
            outline(graphics, camera, selected, SELECTED_MARGIN_METRES, Color.WHITE, 5);
            outline(graphics, camera, selected, SELECTED_MARGIN_METRES, SELECTED, 2.5);
        }
        if (grid || slow) paintLegend(graphics, camera);
    }

    static int gridMetres(double pixelsPerMetre) {
        return pixelsPerMetre >= FINE_GRID_FROM_PIXELS_PER_METRE ? 5 : 10;
    }

    /** The longest round distance that fits the legend. Less than a metre when zoomed in on a large screen. */
    static double scaleMetres(double pixelsPerMetre) {
        double longest = SCALE_METRES[0];
        for (double metres : SCALE_METRES) if (metres * pixelsPerMetre <= MAX_SCALE_PIXELS) longest = metres;
        return longest;
    }

    static String scaleText(double pixelsPerMetre) {
        double metres = scaleMetres(pixelsPerMetre);
        return (metres < 1 ? String.valueOf(metres) : String.valueOf((int) metres))
                + " m, grid " + gridMetres(pixelsPerMetre);
    }

    private static void paintGrid(GraphicsContext graphics, Camera camera) {
        int metres = gridMetres(camera.pixelsPerMetre());
        if (metres * camera.pixelsPerMetre() < MIN_GRID_PIXELS) return;
        Point from = camera.toWorld(0, 0);
        Point to = camera.toWorld(camera.width(), camera.height());
        graphics.setLineWidth(1);
        for (long i = (long) Math.ceil(from.x() / metres); i * metres <= to.x(); i++) {
            double x = Math.floor(camera.screenX(i * metres)) + 0.5;
            graphics.setStroke(i == 0 ? AXIS : GRID);
            graphics.strokeLine(x, 0, x, camera.height());
        }
        for (long i = (long) Math.ceil(from.y() / metres); i * metres <= to.y(); i++) {
            double y = Math.floor(camera.screenY(i * metres)) + 0.5;
            graphics.setStroke(i == 0 ? AXIS : GRID);
            graphics.strokeLine(0, y, camera.width(), y);
        }
    }

    /** Dashed while it still creeps, so that colour is not the only difference. */
    private static void paintSlow(GraphicsContext graphics, Camera camera, Vehicle vehicle) {
        useSlowStyle(graphics, vehicle.stopped());
        outline(graphics, camera, vehicle, SLOW_MARGIN_METRES, vehicle.stopped() ? STOPPED : SLOW, 2.5);
        graphics.setLineDashes();
    }

    private static void useSlowStyle(GraphicsContext graphics, boolean stopped) {
        if (stopped) graphics.setLineDashes();
        else graphics.setLineDashes(5, 4);
    }

    /** With a line from the middle to the front. */
    private static void paintBounds(GraphicsContext graphics, Camera camera, Vehicle vehicle) {
        outline(graphics, camera, vehicle, 0, BOUNDS, 1.25);
        Point centre = vehicle.centre();
        double half = vehicle.length() / 2;
        graphics.strokeLine(camera.screenX(centre.x()), camera.screenY(centre.y()),
                camera.screenX(centre.x() + half * vehicle.heading().x()),
                camera.screenY(centre.y() + half * vehicle.heading().y()));
    }

    private static void outline(GraphicsContext graphics, Camera camera, Vehicle vehicle, double margin,
            Color color, double width) {
        List<Point> corners = VehicleBox.corners(vehicle, margin);
        double[] x = corners.stream().mapToDouble(corner -> camera.screenX(corner.x())).toArray();
        double[] y = corners.stream().mapToDouble(corner -> camera.screenY(corner.y())).toArray();
        graphics.setStroke(color);
        graphics.setLineWidth(width);
        graphics.strokePolygon(x, y, x.length);
    }

    private void paintLegend(GraphicsContext graphics, Camera camera) {
        double height = ((grid ? 1 : 0) + (slow ? 2 : 0)) * LEGEND_ROW + 8;
        double left = LEGEND_MARGIN;
        double y = camera.height() - LEGEND_MARGIN - height;
        graphics.setFill(LEGEND);
        graphics.fillRoundRect(left, y, LEGEND_WIDTH, height, 12, 12);
        graphics.setFont(Font.font("Inter Medium", 12));
        graphics.setFill(TEXT);
        y += 4 + LEGEND_ROW / 2;
        if (grid) {
            double scale = camera.pixelsPerMetre();
            double end = left + 10 + scaleMetres(scale) * scale;
            graphics.setStroke(TEXT);
            graphics.setLineWidth(2);
            graphics.strokeLine(left + 10, y, end, y);
            graphics.strokeLine(left + 10, y - 4, left + 10, y + 4);
            graphics.strokeLine(end, y - 4, end, y + 4);
            graphics.fillText(scaleText(scale), end + 8, y + 4);
            y += LEGEND_ROW;
        }
        if (!slow) return;
        for (boolean stopped : new boolean[] {false, true}) {
            useSlowStyle(graphics, stopped);
            graphics.setStroke(stopped ? STOPPED : SLOW);
            graphics.setLineWidth(2.5);
            graphics.strokeLine(left + 10, y, left + 34, y);
            graphics.fillText(stopped ? "Standing still" : "5 km/h or less", left + 42, y + 4);
            y += LEGEND_ROW;
        }
        graphics.setLineDashes();
    }
}
