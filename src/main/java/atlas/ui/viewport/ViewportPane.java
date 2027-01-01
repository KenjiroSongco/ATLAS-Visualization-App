package atlas.ui.viewport;

import atlas.road.Point;
import java.util.Objects;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

/**
 * A canvas that fills whatever space it is given, with rounded corners. It is redrawn during layout,
 * so several changes before a frame cost one redraw, and nothing runs while the size and the view stay
 * the same.
 */
public final class ViewportPane extends Region {
    /** Twice the 14px corner radius of .viewport-host in atlas.css. */
    private static final double ARC = 28;

    /** What is shown in place of the chosen view. Unlike a view, it may lie anywhere. */
    private record Tracked(double zoom, Point centre) {}

    private final Canvas canvas = new Canvas();
    private ViewportPainter painter = (graphics, camera) -> {};
    /** Drawn on top, or null. */
    private ViewportPainter overlay;
    private boolean painterChanged;
    private View view = View.FIT;
    /** Null unless something is tracked. */
    private Tracked tracked;
    private Runnable onTakeOver = () -> {};
    /** The view at the last layout, to tell whether the drawing is out of date. */
    private View laidOutView = view;

    public ViewportPane() {
        // Unmanaged, so the canvas's current size never counts as space this pane asks for.
        canvas.setManaged(false);
        getChildren().add(canvas);
        setMouseTransparent(true);

        var clip = new Rectangle();
        clip.setArcWidth(ARC);
        clip.setArcHeight(ARC);
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
    }

    /** Replaces what is drawn, starting with the next layout. */
    public void setPainter(ViewportPainter painter) {
        this.painter = Objects.requireNonNull(painter, "painter");
        painterChanged = true;
        requestLayout();
    }

    /** Draws again with the next layout, for a painter that would now draw something else. */
    public void repaint() {
        painterChanged = true;
        requestLayout();
    }

    /** Draws something over the painter's drawing, with the same camera, or nothing if it is null. */
    public void setOverlay(ViewportPainter overlay) {
        if (overlay == this.overlay) return;
        this.overlay = overlay;
        repaint();
    }

    public View view() {
        return view;
    }

    /** The camera for the current size, which must not be empty. */
    public Camera camera() {
        if (tracked == null) return view.camera(getWidth(), getHeight());
        return new Camera(getWidth(), getHeight(), tracked.centre(),
                Camera.fit(getWidth(), getHeight()).pixelsPerMetre() * tracked.zoom());
    }

    /**
     * Shows a place in the middle instead of the chosen view, until {@link #stopTracking} or until the user
     * moves the view. Call again whenever the place moves.
     *
     * @param centre in the metres of a fitted view, without its limits
     */
    public void track(double zoom, Point centre) {
        var next = new Tracked(zoom, centre);
        if (next.equals(tracked)) return;
        tracked = next;
        repaint();
    }

    public boolean isTracking() {
        return tracked != null;
    }

    /** Goes back to the chosen view. */
    public void stopTracking() {
        if (tracked == null) return;
        tracked = null;
        repaint();
    }

    /** Called when the user moves the view while something is tracked, which ends it. */
    public void setOnTakeOver(Runnable action) {
        onTakeOver = action;
    }

    /** To be called before the user moves the view. It goes on from what is shown, as far as its limits allow. */
    void takeOver() {
        if (tracked == null) return;
        view = new View(tracked.zoom(), tracked.centre());
        stopTracking();
        onTakeOver.run();
    }

    /** Changes what part of the world is shown, starting with the next layout. Resizing keeps it. */
    public void setView(View view) {
        if (view.equals(this.view)) return;
        this.view = view;
        requestLayout();
    }

    @Override protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        if (!painterChanged && view.equals(laidOutView)
                && width == canvas.getWidth() && height == canvas.getHeight()) return;
        painterChanged = false;
        laidOutView = view;
        canvas.setWidth(width);
        canvas.setHeight(height);
        if (width > 0 && height > 0) redraw(camera());
    }

    private void redraw(Camera camera) {
        GraphicsContext graphics = canvas.getGraphicsContext2D();
        graphics.clearRect(0, 0, camera.width(), camera.height());
        paint(painter, graphics, camera);
        if (overlay != null) paint(overlay, graphics, camera);
    }

    private static void paint(ViewportPainter painter, GraphicsContext graphics, Camera camera) {
        graphics.save();
        try {
            painter.paint(graphics, camera);
        } finally {
            graphics.restore();
        }
    }
}
