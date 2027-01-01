package atlas.ui.viewport;

import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;

/**
 * Zooming and panning with the mouse and the keyboard. The wheel zooms at the pointer, dragging pans
 * and a double click resets. The keys work only while the host has the focus, which the mouse never
 * gives it.
 */
public final class ViewportNavigation {
    /** One notch of an ordinary wheel is 40 pixels, so four notches double the zoom. */
    private static final double WHEEL_PIXELS_PER_DOUBLING = 160;
    /** The most one event may count for, so that a fast wheel does not make the view jump. */
    private static final double MAX_WHEEL_PIXELS = 80;
    private static final double KEY_ZOOM = 1.25;
    /** How far an arrow key pans, as a part of the viewport's shorter side. */
    private static final double KEY_PAN = 0.1;

    private final ViewportPane pane;
    private boolean dragging;
    private double lastSceneX;
    private double lastSceneY;

    private ViewportNavigation(ViewportPane pane) {
        this.pane = pane;
    }

    /** Lets the host, which receives the input, control what the pane shows. */
    public static void install(Node host, ViewportPane pane) {
        var navigation = new ViewportNavigation(pane);
        host.addEventHandler(ScrollEvent.SCROLL, navigation::scrolled);
        host.addEventHandler(MouseEvent.MOUSE_PRESSED, navigation::pressed);
        host.addEventHandler(MouseEvent.MOUSE_DRAGGED, navigation::dragged);
        host.addEventHandler(MouseEvent.MOUSE_RELEASED, navigation::released);
        host.addEventHandler(MouseEvent.MOUSE_CLICKED, navigation::clicked);
        host.addEventHandler(KeyEvent.KEY_PRESSED, navigation::keyPressed);
    }

    /** Skips inertia, which would go on zooming after the fingers stop, and fingers on a touch screen. */
    private void scrolled(ScrollEvent event) {
        if (event.isInertia() || event.isDirect() || event.getDeltaY() == 0 || event.isShiftDown()
                || event.isControlDown() || event.isAltDown() || event.isMetaDown()) return;
        double pixels = Math.clamp(event.getDeltaY(), -MAX_WHEEL_PIXELS, MAX_WHEEL_PIXELS);
        Point2D pointer = pane.sceneToLocal(event.getSceneX(), event.getSceneY());
        zoom(Math.pow(2, pixels / WHEEL_PIXELS_PER_DOUBLING), pointer.getX(), pointer.getY());
        event.consume();
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) return;
        dragging = true;
        lastSceneX = event.getSceneX();
        lastSceneY = event.getSceneY();
    }

    /** Uses scene positions, because a moving panel can move the host under a still pointer. */
    private void dragged(MouseEvent event) {
        // The release may never arrive, for example if another window takes over.
        if (!event.isPrimaryButtonDown()) dragging = false;
        if (!dragging) return;
        pan(event.getSceneX() - lastSceneX, event.getSceneY() - lastSceneY);
        lastSceneX = event.getSceneX();
        lastSceneY = event.getSceneY();
    }

    private void released(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY) dragging = false;
    }

    private void clicked(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                && event.isStillSincePress()) reset();
    }

    private void reset() {
        pane.takeOver();
        pane.setView(View.FIT);
    }

    /** Uses up the keys it knows, even at a limit: JavaFX would move the focus with the arrows. */
    private void keyPressed(KeyEvent event) {
        if (event.isControlDown() || event.isAltDown() || event.isMetaDown()) return;
        double step = KEY_PAN * Math.min(pane.getWidth(), pane.getHeight());
        switch (event.getCode()) {
            case LEFT, KP_LEFT -> pan(step, 0);
            case RIGHT, KP_RIGHT -> pan(-step, 0);
            case UP, KP_UP -> pan(0, step);
            case DOWN, KP_DOWN -> pan(0, -step);
            case PLUS, EQUALS, ADD -> zoom(KEY_ZOOM, pane.getWidth() / 2, pane.getHeight() / 2);
            case MINUS, SUBTRACT -> zoom(1 / KEY_ZOOM, pane.getWidth() / 2, pane.getHeight() / 2);
            case DIGIT0, NUMPAD0 -> reset();
            default -> {
                return;
            }
        }
        event.consume();
    }

    private void zoom(double factor, double x, double y) {
        if (!hasRoom()) return;
        pane.takeOver();
        pane.setView(pane.view().zoomedAt(factor, x, y, pane.getWidth(), pane.getHeight()));
    }

    private void pan(double dx, double dy) {
        if (!hasRoom()) return;
        pane.takeOver();
        pane.setView(pane.view().panned(dx, dy, pane.getWidth(), pane.getHeight()));
    }

    /** Without a size there is no scale to convert pixels with. */
    private boolean hasRoom() {
        return pane.getWidth() > 0 && pane.getHeight() > 0;
    }
}
