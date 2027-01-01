package atlas.ui;

import atlas.CyclePlan;
import atlas.PhaseInterval;
import atlas.ScoringConfig;
import atlas.ScoringMode;
import atlas.simulation.AdaptivePlan;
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
import javafx.scene.layout.VBox;

/**
 * Fills the scoring card from the real defaults, and the phase, allocation and summary cards from the
 * plan that is playing. If the plan was derived from the cars that are waiting, the queues are shown and
 * the scoring card says so. Otherwise the queues stay blank. An adaptive plan has a card of its own for
 * what was measured. All that belongs to a plan is written once, when its cycle begins.
 */
public class StatusSidebarController {
    private static final int NAME_COLUMN = 0;
    private static final int QUEUE_COLUMN = 1;
    private static final int SCORE_COLUMN = 2;
    private static final int GREEN_COLUMN = 3;
    /** The rows for phases that the view has. More are added while a plan needs them. */
    private static final int USUAL_PHASES = 4;

    private final DoubleProperty progress = new SimpleDoubleProperty();
    /** Who of the initial queue the scores count, or null if they do not count anyone. */
    private String counted;
    /** What the cards show now. */
    private CyclePlan plan;
    private int cycle;
    private MeasuredInputs measuredInputs;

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
    @FXML private Node measuredCard;
    @FXML private Label basisLabel;
    @FXML private Label windowLabel;
    @FXML private VBox laneMeasurements;

    @FXML private void initialize() {
        measuredInputs = new MeasuredInputs(basisLabel, windowLabel, laneMeasurements);
        showScoring(null);
        phaseProgress.maxWidthProperty().bind(phaseTrack.widthProperty().multiply(progress));
    }

    /**
     * The D03 settings, or that the scores only count who waits and could go: at the very start, or as
     * the cycle began because speeds are missing.
     */
    private void showScoring(AdaptivePlan adaptive) {
        if (adaptive != null && adaptive.mode() == ScoringMode.QUEUE_ONLY_FALLBACK) {
            boolean first = adaptive.lanes().getFirst().speed().isEmpty();
            showScoring("Queue-only fallback", "Measured speed", "Not used",
                    "Reason", first ? "First cycle" : "Speed missing");
        } else if (adaptive == null && counted != null) {
            showScoring("Queue-only demand", "Initial queue", counted, "Measured speed", "Not used");
        } else {
            showScoring("D03  /  Experimental", "Reference speed", referenceSpeed(ScoringConfig.DEFAULT),
                    "Sensitivity (alpha)", sensitivity(ScoringConfig.DEFAULT));
        }
    }

    private void showScoring(String title, String firstName, String first, String secondName, String second) {
        scoringTitleLabel.setText(title);
        referenceSpeedNameLabel.setText(firstName);
        referenceSpeedLabel.setText(first);
        sensitivityNameLabel.setText(secondName);
        sensitivityLabel.setText(second);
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

    /**
     * Call whenever something else is run.
     *
     * @param counted who of the initial queue the scores count, such as "Eligible cars", or null if they do not
     */
    void open(DemoPlayback playback, String counted) {
        this.counted = counted;
        showPlan(playback);
    }

    /** Everything that stays the same until the next cycle begins. */
    private void showPlan(DemoPlayback playback) {
        plan = playback.plan();
        cycle = playback.cycleIndex();
        AdaptivePlan adaptive = playback.adaptivePlan().orElse(null);
        showScoring(adaptive);
        show(measuredCard, adaptive != null);
        if (adaptive != null) measuredInputs.show(adaptive, playback.previousCycle());

        List<PhaseInterval> phases = plan.intervals();
        showRows(phases.size());
        sizeColumns(phases.stream().anyMatch(phase -> phase.label().startsWith("Phase ")));
        for (int i = 0; i < phases.size(); i++) {
            PhaseInterval phase = phases.get(i);
            String score = unrounded(phase.score(), 0);
            cell(NAME_COLUMN, i + 1).setText(phase.label());
            cell(QUEUE_COLUMN, i + 1).setText(adaptive != null ? String.valueOf(queue(adaptive, phase))
                    : counted != null ? score : "—");
            // Combined from several lanes, an adaptive score can have any number of digits.
            cell(SCORE_COLUMN, i + 1).setText(adaptive != null ? oneDecimal(phase.score()) : score);
            cell(GREEN_COLUMN, i + 1).setText(oneDecimal(phase.greenSeconds()));
        }
        totalGreenLabel.setText(oneDecimal(plan.totalGreenSeconds()) + " s");
        totalClearanceLabel.setText(oneDecimal(plan.totalClearanceSeconds()) + " s");
    }

    /** Everyone who waits in a lane of the phase and could go, on the road or outside. */
    private static int queue(AdaptivePlan plan, PhaseInterval phase) {
        return plan.lanes().stream().filter(lane -> lane.lane().phase().label().equals(phase.label()))
                .mapToInt(AdaptivePlan.Lane::queue).sum();
    }

    /** Gives the allocation table a row for each phase, and lower ones if there are more than usual. */
    private void showRows(int phases) {
        allocationTable.getChildren().removeIf(node -> index(GridPane.getRowIndex(node)) > USUAL_PHASES);
        for (Node node : allocationTable.getChildren()) show(node, index(GridPane.getRowIndex(node)) <= phases);
        for (int row = USUAL_PHASES + 1; row <= phases; row++) {
            var line = new Region();
            line.getStyleClass().add("table-row");
            allocationTable.add(line, NAME_COLUMN, row, GREEN_COLUMN + 1, 1);
            for (int column = NAME_COLUMN; column <= GREEN_COLUMN; column++) {
                var cell = new Label();
                cell.getStyleClass().add("table-cell-text");
                allocationTable.add(cell, column, row);
            }
        }
        allocationCard.getStyleClass().remove("many-phases");
        if (phases > USUAL_PHASES) allocationCard.getStyleClass().add("many-phases");
    }

    /**
     * Custom phases are called "Phase 4", which is wider than the names of the demos. At constrained
     * density the columns are at their minimum, so the queue and score make room and the sum stays.
     */
    private void sizeColumns(boolean numbered) {
        var columns = allocationTable.getColumnConstraints();
        columns.get(NAME_COLUMN).setMinWidth(numbered ? 60 : 54);
        columns.get(QUEUE_COLUMN).setMinWidth(numbered ? 41 : 44);
        columns.get(SCORE_COLUMN).setMinWidth(numbered ? 41 : 44);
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
        // A restart makes new plans too, so the first cycle is never mistaken for the one shown.
        if (playback.plan() != plan || playback.cycleIndex() != cycle) showPlan(playback);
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
