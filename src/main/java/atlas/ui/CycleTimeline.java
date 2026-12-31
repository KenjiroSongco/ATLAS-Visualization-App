package atlas.ui;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import java.util.ArrayList;
import java.util.List;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

/**
 * One cycle drawn to scale: a block per green, with the track showing through for each clearance, and a
 * playhead. A phase is named only where its name fits. Empty until it has a plan.
 */
final class CycleTimeline extends Region {
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    /** A 3px line with a pale edge of 1px on both sides, so that it shows on every block. */
    private static final double PLAYHEAD_WIDTH = 5;
    /** How far the playhead reaches past the track, above and below. */
    private static final double PLAYHEAD_OVERHANG = 3;
    private static final double SPACE_AROUND_NAME = 12;

    private final List<Region> blocks = new ArrayList<>();
    private final List<Label> names = new ArrayList<>();
    private final Region playhead = new Region();
    private CyclePlan plan;
    private double seconds;

    CycleTimeline() {
        playhead.getStyleClass().add("playhead");
        setMouseTransparent(true);
    }

    void setPlan(CyclePlan plan) {
        this.plan = plan;
        blocks.clear();
        names.clear();
        for (PhaseInterval phase : plan.intervals()) {
            var block = new Region();
            block.getStyleClass().add("phase-block");
            blocks.add(block);
            var name = new Label(phase.label());
            name.getStyleClass().add("phase-name");
            names.add(name);
        }
        getChildren().setAll(blocks);
        getChildren().addAll(names);
        getChildren().add(playhead);
    }

    /** @param active the index of the phase whose green or clearance it is, or -1 for none */
    void show(double seconds, int active) {
        this.seconds = seconds;
        for (int i = 0; i < blocks.size(); i++) {
            blocks.get(i).pseudoClassStateChanged(ACTIVE, i == active);
            names.get(i).pseudoClassStateChanged(ACTIVE, i == active);
        }
        placePlayhead();
    }

    private double x(double time) {
        return time / plan.cycleSeconds() * getWidth();
    }

    /** By translation, which needs no layout, as this happens on every frame. */
    private void placePlayhead() {
        if (plan != null) playhead.setTranslateX(x(seconds) - PLAYHEAD_WIDTH / 2);
    }

    // The track decides the size. The blocks fill whatever it gives.
    @Override protected double computeMinWidth(double height) {
        return 0;
    }

    @Override protected double computeMinHeight(double width) {
        return 0;
    }

    @Override protected double computePrefWidth(double height) {
        return 0;
    }

    @Override protected double computePrefHeight(double width) {
        return 0;
    }

    @Override protected void layoutChildren() {
        if (plan == null) return;
        double height = getHeight();
        for (int i = 0; i < blocks.size(); i++) {
            PhaseInterval phase = plan.intervals().get(i);
            double from = snapPositionX(x(phase.greenStart()));
            double width = snapPositionX(x(phase.greenEnd())) - from;
            blocks.get(i).resizeRelocate(from, 0, width, height);

            Label name = names.get(i);
            double nameWidth = snapSizeX(name.prefWidth(-1));
            double nameHeight = snapSizeY(name.prefHeight(-1));
            name.setVisible(nameWidth + SPACE_AROUND_NAME <= width);
            name.resizeRelocate(snapPositionX(from + (width - nameWidth) / 2),
                    snapPositionY((height - nameHeight) / 2), nameWidth, nameHeight);
        }
        playhead.resizeRelocate(0, -PLAYHEAD_OVERHANG, PLAYHEAD_WIDTH, height + 2 * PLAYHEAD_OVERHANG);
        placePlayhead();
    }
}
