package atlas.ui;

import atlas.road.Approach;
import atlas.road.ArmLayout;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.simulation.PhaseScheme;
import atlas.simulation.RoadNames;
import atlas.simulation.RoadScenario;
import atlas.simulation.VehicleMix;
import atlas.simulation.VehiclePreset;
import atlas.ui.DemandField.Part;
import atlas.ui.RoadEditorModel.Tab;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * The controls of the road editor. Each of them changes the model at once and is then shown again from
 * it, so none holds a state of its own, apart from typed text that is not a usable number.
 */
public class RoadEditorController {
    /** A measurement with its input and the place for advice about it. */
    private record Entry(TextField field, Label advice) {}

    private final Map<RoadDimension, Entry> entries = new EnumMap<>(RoadDimension.class);
    private RoadEditorModel model;
    private Runnable onClose = () -> {};
    private ChoiceButtons<RoadPreset> presets;
    private ChoiceButtons<Approach> arms;
    private ChoiceButtons<Integer> inboundCounts;
    private ChoiceButtons<Integer> outboundCounts;
    private ChoiceButtons<PhaseScheme> schemes;
    private ChoiceButtons<Integer> phaseCounts;
    private LaneUseRows laneRows;
    private PhaseAssignmentGrid assignments;
    private ChoiceButtons<Tab> tabs;
    private ChoiceButtons<VehiclePreset> vehiclePresets;
    private VehicleShareRows shareRows;
    private ChoiceButtons<Approach> demandArms;
    private List<DemandRows> demandRows;
    private boolean refreshing;

    @FXML private HBox editorTabs;
    @FXML private ScrollPane roadEditorScroll;
    @FXML private ScrollPane vehicleEditorScroll;
    @FXML private VBox vehiclePresetList;
    @FXML private Label vehicleNote;
    @FXML private VBox shareList;
    @FXML private Label shareTotal;
    @FXML private ScrollPane demandEditorScroll;
    @FXML private HBox demandArmChoice;
    @FXML private Label arrivalsHeading;
    @FXML private VBox arrivalList;
    @FXML private Label turnSharesHeading;
    @FXML private VBox turnShareList;
    @FXML private Label turnShareTotal;
    @FXML private Label turnShareNote;
    @FXML private VBox surgeList;
    @FXML private VBox seedList;
    @FXML private VBox presetList;
    @FXML private Label laneWidthName;
    @FXML private TextField laneWidthField;
    @FXML private Label laneWidthAdvice;
    @FXML private Label cornerRadiusName;
    @FXML private TextField cornerRadiusField;
    @FXML private Label cornerRadiusAdvice;
    @FXML private HBox armChoice;
    @FXML private HBox inboundChoice;
    @FXML private HBox outboundChoice;
    @FXML private Label lanesHeading;
    @FXML private VBox laneList;
    @FXML private VBox schemeList;
    @FXML private Label schemeNote;
    @FXML private VBox customPhases;
    @FXML private HBox phaseCountChoice;
    @FXML private GridPane assignmentGrid;
    @FXML private Label editorStatus;
    @FXML private Button applyRoadButton;
    @FXML private Button undoRoadButton;

    void connect(RoadEditorModel model, Runnable onClose) {
        this.model = model;
        this.onClose = onClose;
        tabs = new ChoiceButtons<>(editorTabs, "tab", List.of(Tab.values()),
                Tab::title, tab -> tab.title() + " settings", model::selectTab);
        presets = new ChoiceButtons<>(presetList, "preset", List.of(RoadPreset.values()),
                RoadPreset::title, preset -> preset.title() + " road", model::usePreset);
        enter(RoadDimension.LANE_WIDTH, laneWidthName, laneWidthField, laneWidthAdvice);
        enter(RoadDimension.CORNER_RADIUS, cornerRadiusName, cornerRadiusField, cornerRadiusAdvice);

        arms = new ChoiceButtons<>(armChoice, "arm", List.of(Approach.values()),
                RoadNames::of, approach -> "Edit the " + RoadNames.of(approach) + " arm", model::selectArm);
        List<Integer> laneCounts = IntStream.rangeClosed(ArmLayout.MIN_LANES, ArmLayout.MAX_LANES).boxed().toList();
        inboundCounts = new ChoiceButtons<>(inboundChoice, "inbound", laneCounts,
                String::valueOf, count -> "Inbound lanes: " + count, count -> model.editRoad(road ->
                        road.withLaneCounts(model.arm(), count, road.arm(model.arm()).outboundLanes())));
        outboundCounts = new ChoiceButtons<>(outboundChoice, "outbound", laneCounts,
                String::valueOf, count -> "Outbound lanes: " + count, count -> model.editRoad(road ->
                        road.withLaneCounts(model.arm(), road.arm(model.arm()).inboundLanes(), count)));
        laneRows = new LaneUseRows(laneList, model);

        schemes = new ChoiceButtons<>(schemeList, "scheme", List.of(PhaseScheme.values()),
                PhaseScheme::title, scheme -> scheme.title() + ". " + scheme.description(),
                scheme -> model.edit(draft -> draft.withScheme(scheme)));
        phaseCounts = new ChoiceButtons<>(phaseCountChoice, "phases",
                IntStream.rangeClosed(RoadScenario.MIN_PHASES, RoadScenario.MAX_PHASES).boxed().toList(),
                String::valueOf, count -> count + " phases",
                count -> model.edit(draft -> draft.withCustomPhases(count)));
        assignments = new PhaseAssignmentGrid(assignmentGrid, model);

        vehiclePresets = new ChoiceButtons<>(vehiclePresetList, "fleet", List.of(VehiclePreset.values()),
                VehiclePreset::title, preset -> preset.title() + ". " + preset.description(), model::useVehicles);
        shareRows = new VehicleShareRows(shareList, model);

        demandArms = new ChoiceButtons<>(demandArmChoice, "demand-arm", List.of(Approach.values()),
                RoadNames::of, approach -> "Edit the traffic from " + RoadNames.of(approach), model::selectArm);
        demandRows = List.of(new DemandRows(arrivalList, model, Part.ARRIVALS),
                new DemandRows(turnShareList, model, Part.TURNS), new DemandRows(surgeList, model, Part.SURGE),
                new DemandRows(seedList, model, Part.SEED));
    }

    private void enter(RoadDimension dimension, Label name, TextField field, Label advice) {
        name.setLabelFor(field);
        entries.put(dimension, new Entry(field, advice));
        field.textProperty().addListener((property, was, text) -> {
            if (!refreshing) model.enter(dimension, text);
        });
    }

    /** One of a number of columns that share the width of a grid equally. */
    static ColumnConstraints equalColumn(int columns) {
        var column = new ColumnConstraints();
        column.setPercentWidth(100.0 / columns);
        return column;
    }

    /** Shows the model. */
    void refresh() {
        RoadLayout road = model.draft().road();
        presets.select(model.chosenPreset());
        entries.forEach((dimension, entry) -> refresh(dimension, entry, road));

        Approach arm = model.arm();
        arms.select(arm);
        inboundCounts.select(road.arm(arm).inboundLanes());
        outboundCounts.select(road.arm(arm).outboundLanes());
        lanesHeading.setText("Turns from the " + RoadNames.of(arm) + " arm");
        laneRows.refresh();

        PhaseScheme scheme = model.draft().scheme();
        schemes.select(scheme);
        schemeNote.setText(scheme.description());
        show(customPhases, scheme == PhaseScheme.CUSTOM);
        phaseCounts.select(model.draft().customPhases());
        assignments.refresh();

        // Each part has a scroll area of its own, so that it is where it was when it comes back.
        tabs.select(model.tab());
        show(roadEditorScroll, model.tab() == Tab.ROAD);
        show(vehicleEditorScroll, model.tab() == Tab.VEHICLES);
        show(demandEditorScroll, model.tab() == Tab.DEMAND);
        VehiclePreset vehicles = model.chosenVehicles();
        vehiclePresets.select(vehicles);
        vehicleNote.setText(vehicles == null ? "A mix of your own." : vehicles.description());
        shareRows.refresh();
        shareTotal.setText(VehicleMix.total(model.draft().shares()) + " %");
        shareTotal.pseudoClassStateChanged(NumberBox.INVALID, !model.sharesAddUp());

        demandArms.select(arm);
        arrivalsHeading.setText("Vehicles from " + RoadNames.of(arm));
        turnSharesHeading.setText("Turns from " + RoadNames.of(arm));
        demandRows.forEach(DemandRows::refresh);
        turnShareTotal.setText(model.turnTotal() + " %");
        turnShareTotal.pseudoClassStateChanged(NumberBox.INVALID, !model.turnsAddUp());
        turnShareNote.setText(model.draft().demand().arm(arm).usualTurns()
                ? "The usual shares of what the road permits." : "Shares of your own.");

        boolean ready = model.canApply();
        editorStatus.setText(ready ? model.status() : model.status() + ", listed on the right");
        applyRoadButton.setDisable(!ready);
        undoRoadButton.setDisable(model.appliedDraft() == null || model.isApplied());
    }

    /** Leaves the text alone if it means the same number, so that typing is never interrupted. */
    private void refresh(RoadDimension dimension, Entry entry, RoadLayout road) {
        String problem = model.entryProblem(dimension);
        double metres = dimension.of(road);
        if (problem == null && dimension.parse(entry.field().getText()).orElse(Double.NaN) != metres) {
            refreshing = true;
            try {
                entry.field().setText(RoadDimension.format(metres));
            } finally {
                refreshing = false;
            }
        }
        entry.field().pseudoClassStateChanged(NumberBox.INVALID, problem != null);
        entry.advice().setText(problem == null ? "" : problem);
        show(entry.advice(), problem != null);
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    @FXML private void close() {
        onClose.run();
    }

    @FXML private void useUsualTurns() {
        model.editRoad(road -> road.withDefaultConnections(model.arm()));
    }

    @FXML private void useUsualShares() {
        model.useUsualShares();
    }

    @FXML private void apply() {
        model.apply();
    }

    /** The button is disabled afterwards, so the focus moves on to its neighbour. */
    @FXML private void undo() {
        boolean focused = undoRoadButton.isFocused();
        model.undo();
        if (focused) applyRoadButton.requestFocus();
    }
}
