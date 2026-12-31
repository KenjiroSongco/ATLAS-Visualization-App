package atlas.ui;

import atlas.ScoringConfig;
import java.math.BigDecimal;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;

/** Fills the scoring card from the real defaults. The other cards have no data source yet. */
public class StatusSidebarController {
    @FXML private Label referenceSpeedLabel;
    @FXML private Label sensitivityLabel;
    @FXML private Node allocationCard;
    @FXML private Node scoringCard;
    @FXML private Node cycleSummaryCard;

    @FXML private void initialize() {
        referenceSpeedLabel.setText(referenceSpeed(ScoringConfig.DEFAULT));
        sensitivityLabel.setText(sensitivity(ScoringConfig.DEFAULT));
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
