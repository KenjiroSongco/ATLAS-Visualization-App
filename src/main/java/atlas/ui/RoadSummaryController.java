package atlas.ui;

import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.ArmLayout;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.road.Turn;
import atlas.simulation.ArmDemand;
import atlas.simulation.RoadNames;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.SignalGroup;
import atlas.simulation.Surge;
import atlas.simulation.T12Demo;
import atlas.simulation.VehiclePreset;
import atlas.simulation.VehicleType;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Sums up a road, its phases and its traffic and lists what is wrong with them. Also runs the applied road
 * and leads back to the demonstration.
 */
public class RoadSummaryController {
    private Runnable onRun = () -> {};
    private Runnable onReturn = () -> {};

    @FXML private Label checkStatus;
    @FXML private Label checkNote;
    @FXML private VBox problemList;
    @FXML private Label roadName;
    @FXML private GridPane armTable;
    @FXML private Label laneWidthValue;
    @FXML private Label cornerRadiusValue;
    @FXML private Label schemeName;
    @FXML private VBox phaseList;
    @FXML private Label timingNote;
    @FXML private Label vehiclesName;
    @FXML private VBox vehicleList;
    @FXML private VBox demandList;
    @FXML private Button runButton;
    @FXML private Button returnButton;

    /** The texts of the arms' lane counts, inbound then outbound. */
    private final Label[][] counts = new Label[Approach.values().length][2];

    @FXML private void initialize() {
        returnButton.setText("Return to " + T12Demo.NAME + " demo");
        for (Approach approach : Approach.values()) {
            int row = 1 + approach.ordinal();
            armTable.add(styled(RoadNames.of(approach), "table-cell-text"), 0, row);
            for (int i = 0; i < 2; i++) {
                counts[approach.ordinal()][i] = styled("", "table-cell-text");
                armTable.add(counts[approach.ordinal()][i], 1 + i, row);
            }
        }
    }

    void setOnRun(Runnable action) {
        onRun = action;
    }

    void setOnReturn(Runnable action) {
        onReturn = action;
    }

    /**
     * @param phases empty while there are problems
     * @param note says more about the status
     * @param runnable whether what is shown is the applied road
     */
    void show(ScenarioDraft draft, List<SignalGroup> phases, List<String> problems, String status, String note,
            boolean runnable) {
        runButton.setDisable(!runnable);
        checkStatus.setText(status);
        checkNote.setText(note);
        problemList.getChildren().setAll(problems.stream()
                .map(problem -> wrapping(problem, "problem")).toList());
        show(problemList, !problems.isEmpty());

        RoadLayout road = draft.road();
        RoadPreset preset = RoadEditorModel.presetOf(road);
        roadName.setText(preset == null ? "Custom road" : preset.title());
        for (Approach approach : Approach.values()) {
            ArmLayout arm = road.arm(approach);
            counts[approach.ordinal()][0].setText(String.valueOf(arm.inboundLanes()));
            counts[approach.ordinal()][1].setText(String.valueOf(arm.outboundLanes()));
        }
        laneWidthValue.setText(RoadDimension.format(road.laneWidth()) + " m");
        cornerRadiusValue.setText(RoadDimension.format(road.cornerRadius()) + " m");

        schemeName.setText(draft.scheme().title());
        phaseList.getChildren().setAll(phases.stream().map(RoadSummaryController::phase).toList());
        timingNote.setText(phases.isEmpty() ? "Shown once everything is fixed." : timing(phases.size()));

        VehiclePreset vehicles = RoadEditorModel.vehiclePresetOf(draft);
        vehiclesName.setText(vehicles == null ? "Custom mix" : vehicles.title());
        vehicleList.getChildren().setAll(draft.shares().entrySet().stream()
                .map(share -> vehicle(share.getKey(), share.getValue())).toList());

        demandList.getChildren().setAll(Stream.of(Approach.values())
                .map(approach -> entry(RoadNames.of(approach), demand(draft, approach))).toList());
        demandList.getChildren().addAll(entry("Surge", surge(draft.demand().surge())),
                entry("Seed", String.valueOf(draft.demand().seed())));
    }

    /** Such as "8 waiting, then 400 to 600 per hour. Left 20 %, straight 60 %, right 20 %." */
    static String demand(ScenarioDraft draft, Approach approach) {
        ArmDemand arm = draft.demand().arm(approach);
        Map<Turn, Integer> turns = arm.turnsOn(draft.road(), approach);
        return arm.queue() + " waiting, then " + arm.startRate() + " to " + arm.endRate() + " per hour. Left "
                + turns.get(Turn.LEFT) + " %, straight " + turns.get(Turn.STRAIGHT) + " %, right "
                + turns.get(Turn.RIGHT) + " %.";
    }

    private static String surge(Surge surge) {
        return surge.extraPercent() == 0 ? "None"
                : surge.extraPercent() + " % more from " + surge.from() + " to " + surge.to() + " s";
    }

    private static Node vehicle(VehicleType type, int percent) {
        var gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        return new HBox(styled(type.title(), "field-name"), gap, styled(percent + " %", "field-value"));
    }

    /** How the cycle divides into green and clearance. How the green is shared depends on the traffic. */
    static String timing(int phases) {
        TimingConfig timing = TimingConfig.DEFAULT;
        return String.format(Locale.ROOT, "%s s cycle: %s s green, %s s clearance",
                RoadDimension.format(timing.cycle()), RoadDimension.format(timing.budget(phases)),
                RoadDimension.format(phases * timing.clearance()));
    }

    private static Node phase(SignalGroup group) {
        return entry(group.label(), group.description());
    }

    private static Node entry(String name, String description) {
        var entry = new VBox(wrapping(name, "field-value"), wrapping(description, "editor-note"));
        entry.getStyleClass().add("phase-entry");
        return entry;
    }

    private static Label wrapping(String text, String styleClass) {
        Label label = styled(text, styleClass);
        label.setWrapText(true);
        return label;
    }

    private static Label styled(String text, String styleClass) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    @FXML private void runTraffic() {
        onRun.run();
    }

    @FXML private void returnToTraffic() {
        onReturn.run();
    }
}
