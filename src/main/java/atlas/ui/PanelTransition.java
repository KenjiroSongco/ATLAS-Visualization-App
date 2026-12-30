package atlas.ui;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.value.ObservableValue;
import javafx.util.Duration;

/**
 * How far one panel is open, from 0 (closed) to 1 (open). One timeline runs forwards to open and
 * backwards to close, so changing your mind midway continues from where the panel is.
 */
final class PanelTransition {
    static final Duration DURATION = Duration.millis(250);

    private final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper(this, "progress");
    private final Timeline timeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(progress, 0.0)),
            new KeyFrame(DURATION, new KeyValue(progress, 1.0, Interpolator.EASE_BOTH)));

    PanelTransition(ObservableValue<Boolean> open) {
        open.addListener((property, was, now) -> {
            timeline.setRate(now ? 1 : -1);
            timeline.play(); // no effect when already running: the new rate turns it around
        });
    }

    ReadOnlyDoubleProperty progressProperty() {
        return progress.getReadOnlyProperty();
    }

    Animation animation() {
        return timeline;
    }
}
