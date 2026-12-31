package atlas.ui;

import java.util.function.DoubleUnaryOperator;
import javafx.beans.value.ObservableDoubleValue;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

/**
 * Gives a panel as much room as its transition has reached. The panel keeps its full size and
 * slides into view, so nothing inside it wraps or shrinks. The gap between the panel and its
 * neighbour is this pane's padding and grows with it.
 */
final class RevealPane extends Region {
    enum Edge { LEFT, BOTTOM }

    /** Twice the 12px corner radius of the panel and its cards. */
    private static final double ARC = 24;

    private final Region panel;
    private final Edge edge;
    private final ObservableDoubleValue progress;
    private final Rectangle clip = new Rectangle();
    private DoubleUnaryOperator limit = gap -> Double.MAX_VALUE;

    private RevealPane(Region panel, Edge edge, ObservableDoubleValue progress) {
        this.panel = panel;
        this.edge = edge;
        this.progress = progress;
        clip.setArcWidth(ARC);
        clip.setArcHeight(ARC);
        progress.addListener(observable -> requestLayout());
    }

    /** Puts a pane in the panel's place and the panel inside it. */
    static RevealPane around(Region panel, Edge edge, ObservableDoubleValue progress) {
        var parent = (Pane) panel.getParent();
        var reveal = new RevealPane(panel, edge, progress);
        int place = parent.getChildren().indexOf(panel);
        parent.getChildren().set(place, reveal);
        reveal.getChildren().add(panel);
        parent.getStyleClass().add("reveals"); // the reveal brings its own gap
        return reveal;
    }

    /** Caps the panel's length, given its gap. Request layout when the answer changes. */
    void limitLength(DoubleUnaryOperator limit) {
        this.limit = limit;
        requestLayout();
    }

    /** The room taken when fully open: the panel and its gap. */
    double fullLength() {
        return panelLength() + gap();
    }

    private double panelLength() {
        double preferred = edge == Edge.LEFT ? panel.prefWidth(-1) : panel.prefHeight(-1);
        return Math.min(preferred, limit.applyAsDouble(gap()));
    }

    private double gap() {
        return edge == Edge.LEFT ? getInsets().getRight() : getInsets().getTop();
    }

    @Override protected double computePrefWidth(double height) {
        return edge == Edge.LEFT ? snapSizeX(progress.get() * fullLength()) : panel.prefWidth(-1);
    }

    @Override protected double computeMinWidth(double height) {
        return edge == Edge.LEFT ? computePrefWidth(height) : panel.minWidth(-1);
    }

    @Override protected double computePrefHeight(double width) {
        return edge == Edge.BOTTOM ? snapSizeY(progress.get() * fullLength()) : panel.prefHeight(-1);
    }

    @Override protected double computeMinHeight(double width) {
        return edge == Edge.BOTTOM ? computePrefHeight(width) : panel.minHeight(-1);
    }

    @Override protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        boolean open = progress.get() >= 1;
        if (edge == Edge.LEFT) {
            double full = panelLength();
            double showing = snapSizeX(progress.get() * full);
            panel.resizeRelocate(showing - full, 0, full, height);
            clip.setWidth(showing);
            clip.setHeight(height);
        } else {
            double full = panelLength();
            double gap = snapSpaceY(progress.get() * gap());
            panel.resizeRelocate(0, gap, width, full);
            clip.setY(gap);
            clip.setWidth(width);
            clip.setHeight(Math.max(0, height - gap));
        }
        // Unclipped once open, so focus rings are never cut.
        setClip(open ? null : clip);
    }
}
