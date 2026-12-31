package atlas.ui.viewport;

import java.util.Objects;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

/**
 * A canvas that fills whatever space it is given, with rounded corners. It is redrawn during layout,
 * so several changes before a frame cost one redraw, and nothing runs while the size stays the same.
 */
public final class ViewportPane extends Region {
    /** Twice the 14px corner radius of .viewport-host in atlas.css. */
    private static final double ARC = 28;

    private final Canvas canvas = new Canvas();
    private ViewportPainter painter = (graphics, camera) -> {};
    private boolean painterChanged;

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

    @Override protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        if (!painterChanged && width == canvas.getWidth() && height == canvas.getHeight()) return;
        painterChanged = false;
        canvas.setWidth(width);
        canvas.setHeight(height);
        if (width > 0 && height > 0) redraw(Camera.fit(width, height));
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
