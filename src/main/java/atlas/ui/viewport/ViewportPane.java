package atlas.ui.viewport;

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

    private final Canvas canvas = new Canvas();
    private ViewportPainter painter = (graphics, camera) -> {};
    private boolean painterChanged;
    private View view = View.FIT;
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

    public View view() {
        return view;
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
        if (width > 0 && height > 0) redraw(view.camera(width, height));
    }

    private void redraw(Camera camera) {
        GraphicsContext graphics = canvas.getGraphicsContext2D();
        graphics.clearRect(0, 0, camera.width(), camera.height());
        graphics.save();
        try {
            painter.paint(graphics, camera);
        } finally {
            graphics.restore();
        }
    }
}
