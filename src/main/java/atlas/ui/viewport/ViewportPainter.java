package atlas.ui.viewport;

import javafx.scene.canvas.GraphicsContext;

/** Draws the contents of the viewport. */
@FunctionalInterface
public interface ViewportPainter {
    /**
     * Draws everything onto an empty canvas. Coordinates are logical pixels, which the camera gives.
     * Changes to the graphics state, such as a transform, are undone afterwards.
     */
    void paint(GraphicsContext graphics, Camera camera);
}
