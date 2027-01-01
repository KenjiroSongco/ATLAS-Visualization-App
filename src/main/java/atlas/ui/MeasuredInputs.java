package atlas.ui;

import atlas.SpeedSummary;
import atlas.simulation.AdaptivePlan;
import atlas.simulation.CompletedCycle;
import atlas.simulation.PhaseLane;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The card with everything that an adaptive plan is based on: why the lanes were scored as they were, what
 * was measured and when, and each lane's numbers. It changes only when a cycle begins, and keeps its labels
 * for as long as the lanes are the same.
 */
final class MeasuredInputs {
    private final Label basisLabel;
    private final Label windowLabel;
    private final Pane laneList;
    private List<PhaseLane> lanes = List.of();
    /** For each lane one label per line of {@link #lines}. */
    private final List<List<Label>> labels = new ArrayList<>();

    MeasuredInputs(Label basisLabel, Label windowLabel, Pane laneList) {
        this.basisLabel = basisLabel;
        this.windowLabel = windowLabel;
        this.laneList = laneList;
    }

    void show(AdaptivePlan plan, Optional<CompletedCycle> previous) {
        basisLabel.setText(basis(plan));
        windowLabel.setText(window(plan, previous));
        List<PhaseLane> now = plan.lanes().stream().map(AdaptivePlan.Lane::lane).toList();
        if (!now.equals(lanes)) build(now);
        for (int i = 0; i < labels.size(); i++) {
            List<String> lines = lines(plan.lanes().get(i));
            for (int line = 0; line < lines.size(); line++) labels.get(i).get(line).setText(lines.get(line));
        }
    }

    private void build(List<PhaseLane> lanes) {
        this.lanes = lanes;
        labels.clear();
        laneList.getChildren().clear();
        for (PhaseLane lane : lanes) {
            var entry = new VBox(label("measured-lane", lane.label()));
            List<Label> details = List.of(label("measured-value", ""), label("measured-value", ""),
                    label("measured-value", ""), label("measured-value", ""));
            entry.getChildren().addAll(details);
            laneList.getChildren().add(entry);
            labels.add(details);
        }
    }

    private static Label label(String styleClass, String text) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE); // or the sidebar would squeeze it instead of scrolling
        return label;
    }

    /** How the lanes were scored and, if speeds were left out, every reason. */
    static String basis(AdaptivePlan plan) {
        return switch (plan.mode()) {
            case SPEED_DEFICIT -> "Scored by D03 from the queues as this cycle began and the speeds of the "
                    + "cycle before.";
            case CONFIGURED_QUEUE_ONLY -> "Scored from queues only, because the sensitivity is 0.";
            case QUEUE_ONLY_FALLBACK -> "Scored from queues only: "
                    + plan.fallbackReasons().stream().collect(Collectors.joining("; ")) + ".";
        };
    }

    /** The cycle in which the speeds were measured. Its length includes holds. */
    static String window(AdaptivePlan plan, Optional<CompletedCycle> previous) {
        if (previous.isEmpty()) return "No cycle has been measured yet.";
        CompletedCycle cycle = previous.get();
        int due = plan.lanes().getFirst().speed().map(SpeedSummary::expectedSamples).orElse(0);
        return String.format(Locale.ROOT, "Cycle %d took %.2f s: %.2f s planned + %.2f s hold. "
                        + "%d samples were due, one per second.", cycle.index() + 1, cycle.realizedSeconds(),
                cycle.plannedSeconds(), Math.max(0, cycle.realizedSeconds() - cycle.plannedSeconds()), due);
    }

    /** The queue, the score, the speed and its coverage of one lane. Always as many lines. */
    static List<String> lines(AdaptivePlan.Lane lane) {
        String speed = "No earlier speed";
        String coverage = "No earlier samples";
        if (lane.speed().isPresent()) {
            SpeedSummary measured = lane.speed().get();
            speed = measured.speed().isPresent()
                    ? String.format(Locale.ROOT, "Average %.1f km/h from %d vehicle readings",
                            measured.speed().getAsDouble(), measured.vehicleObservations())
                    : "No speed: 0 vehicle readings";
            coverage = String.format(Locale.ROOT, "Samples: %d of %d received, %d empty, %d lost",
                    measured.validSamples(), measured.expectedSamples(), measured.emptySamples(),
                    measured.dropouts());
        }
        return List.of(String.format(Locale.ROOT, "Queue %d: %d on road + %d outside",
                        lane.queue(), lane.queueOnRoad(), lane.queueOutside()),
                String.format(Locale.ROOT, "Lane score %.2f", lane.score()), speed, coverage);
    }
}
