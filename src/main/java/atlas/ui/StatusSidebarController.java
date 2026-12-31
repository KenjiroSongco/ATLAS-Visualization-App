package atlas.ui;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.ScoringConfig;
import atlas.simulation.DemoPlayback;
import atlas.simulation.SignalStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * Fills the scoring card from the real defaults, and the phase, allocation and summary cards from the
 * plan that is playing. If the plan was derived from the cars that are waiting, the queues are shown and
 * the scoring card says so. Otherwise the queues stay blank.
 */
public class StatusSidebarController {
    private static final int NAME_COLUMN = 0;
    private static final int QUEUE_COLUMN = 1;
    private static final int SCORE_COLUMN = 2;
    private static final int GREEN_COLUMN = 3;

    private final DoubleProperty progress = new SimpleDoubleProperty();

    @FXML private Label phaseStatusLabel;
    @FXML private Label countdownLabel;
    @FXML private Label countdownUnitLabel;
    @FXML private StackPane phaseTrack;
    @FXML private Region phaseProgress;
    @FXML private GridPane allocationTable;
    @FXML private Label totalGreenLabel;
    @FXML private Label totalClearanceLabel;
    @FXML private Label cycleDurationLabel;
    @FXML private Label scoringTitleLabel;
    @FXML private Label referenceSpeedNameLabel;
    @FXML private Label referenceSpeedLabel;
    @FXML private Label sensitivityNameLabel;
    @FXML private Label sensitivityLabel;
    @FXML private Node allocationCard;
    @FXML private Node scoringCard;
    @FXML private Node cycleSummaryCard;

    @FXML private void initialize() {
        showScoring(false);
        phaseProgress.maxWidthProperty().bind(phaseTrack.widthProperty().multiply(progress));
    }

    /** The D03 settings, or that the scores only count the waiting cars that could go at the start. */
    private void showScoring(boolean queueOnly) {
        scoringTitleLabel.setText(queueOnly ? "Queue-only demand" : "D03  /  Experimental");
        referenceSpeedNameLabel.setText(queueOnly ? "Initial queue" : "Reference speed");
        referenceSpeedLabel.setText(queueOnly ? "Eligible cars" : referenceSpeed(ScoringConfig.DEFAULT));
        sensitivityNameLabel.setText(queueOnly ? "Measured speed" : "Sensitivity (alpha)");
        sensitivityLabel.setText(queueOnly ? "Not used" : sensitivity(ScoringConfig.DEFAULT));
    }

    /** Analytics Studio swaps the allocation and scoring cards for the cycle summary. */
    void showCycleSummary(boolean summary) {
        show(cycleSummaryCard, summary);
        show(allocationCard, !summary);
        show(scoringCard, !summary);
    }

    private static void show(Node card, boolean shown) {
        card.setVisible(shown);
        card.setManaged(shown);
    }

    /** @param scoresAreQueues whether the scores are simply numbers of waiting cars */
    void showPlan(CyclePlan plan, boolean scoresAreQueues) {
        showScoring(scoresAreQueues);
        List<PhaseInterval> phases = plan.intervals();
        for (int i = 0; i < phases.size(); i++) {
            PhaseInterval phase = phases.get(i);
            cell(NAME_COLUMN, i + 1).setText(phase.label());
            cell(QUEUE_COLUMN, i + 1).setText(scoresAreQueues ? unrounded(phase.score(), 0) : "—");
            cell(SCORE_COLUMN, i + 1).setText(unrounded(phase.score(), 0));
            cell(GREEN_COLUMN, i + 1).setText(oneDecimal(phase.greenSeconds()));
        }
        totalGreenLabel.setText(oneDecimal(plan.totalGreenSeconds()) + " s");
        totalClearanceLabel.setText(oneDecimal(plan.totalClearanceSeconds()) + " s");
    }

    /** The label at a place in the allocation table, whose first row holds the headers. */
    private Label cell(int column, int row) {
        for (Node node : allocationTable.getChildren())
            if (node instanceof Label label && index(GridPane.getColumnIndex(node)) == column
                    && index(GridPane.getRowIndex(node)) == row) return label;
        throw new IllegalArgumentException("No allocation cell at column " + column + ", row " + row);
    }

    /** GridPane leaves out the index of a node in the first row or column. */
    private static int index(Integer place) {
        return place == null ? 0 : place;
    }

    /** While a clearance is held, counts up what comes on top of the plan. */
    void show(DemoPlayback playback) {
        SignalStatus status = playback.signal();
        boolean holding = playback.holding();
        phaseStatusLabel.setText(holding ? "All red, clearing" : phaseStatus(status));
        countdownLabel.setText(holding ? "+" + oneDecimal(playback.holdSeconds()) + " s"
                : countdown(status.remainingSeconds()));
        countdownUnitLabel.setText(holding ? "over plan" : "remaining");
        progress.set(status.progress());
        double overrun = playback.overrunSeconds();
        cycleDurationLabel.setText(oneDecimal(playback.plan().cycleSeconds())
                + (overrun > 0 ? " + " + oneDecimal(overrun) : "") + " s");
    }

    static String phaseStatus(SignalStatus status) {
        return switch (status.stage()) {
            case GREEN -> status.phase().label() + " green";
            case YELLOW -> status.phase().label() + " yellow";
            case ALL_RED -> "All red";
            case COMPLETE -> "Cycle complete";
        };
    }

    /** Rounded up, so that it does not read zero while there is time left. */
    static String countdown(double seconds) {
        return oneDecimal(Math.ceil(seconds * 10 - 1e-6) / 10) + " s";
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value + 0.0);
    }

    static String referenceSpeed(ScoringConfig config) {
        return unrounded(config.referenceSpeed(), 0) + " km/h";
    }

    static String sensitivity(ScoringConfig config) {
        return unrounded(config.alpha(), 2);
    }

    /** Every digit of the setting, with at least minDecimals. Does not depend on the locale. */
    private static String unrounded(double value, int minDecimals) {
        BigDecimal exact = BigDecimal.valueOf(value).stripTrailingZeros();
        return exact.setScale(Math.max(minDecimals, exact.scale())).toPlainString();
    }
}
