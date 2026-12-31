package atlas.ui;

import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.Turn;
import atlas.simulation.RoadNames;
import atlas.simulation.RoadScenario;
import atlas.simulation.ScenarioDraft;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;

/** A table of all movements with the number of the phase that releases each, for custom phases. */
final class PhaseAssignmentGrid {
    private static final int COLUMNS = 1 + Turn.values().length;

    private final GridPane grid;
    private final RoadEditorModel model;
    private final Map<Movement, NumberBox> boxes = new LinkedHashMap<>();
    /** How many phases the lists offer. */
    private int offered;

    PhaseAssignmentGrid(GridPane grid, RoadEditorModel model) {
        this.grid = grid;
        this.model = model;
        for (int i = 0; i < COLUMNS; i++)
            grid.getColumnConstraints().add(RoadEditorController.equalColumn(COLUMNS));
    }

    /** Makes new lists only if there is another number of phases, so that the focus stays where it is. */
    void refresh() {
        ScenarioDraft draft = model.draft();
        if (draft.customPhases() != offered) {
            offered = draft.customPhases();
            make();
        }
        List<Movement> permitted = RoadScenario.movements(draft.road());
        boxes.forEach((movement, box) -> {
            boolean usable = permitted.contains(movement);
            Integer phase = usable ? draft.assignments().get(movement) : null;
            box.display(phase, usable, usable && phase == null);
        });
    }

    private void make() {
        boxes.clear();
        grid.getChildren().clear();
        for (Turn turn : Turn.values()) grid.add(header(RoadNames.of(turn)), 1 + turn.ordinal(), 0);
        for (Approach approach : Approach.values()) {
            int row = 1 + approach.ordinal();
            grid.add(new Label(RoadNames.of(approach)), 0, row);
            for (Turn turn : Turn.values()) {
                var movement = new Movement(approach, turn);
                var box = new NumberBox("", offered, "Phase for " + RoadNames.of(movement),
                        phase -> model.edit(draft -> draft.withPhase(movement, phase)));
                box.setId("phase-" + approach + "-" + turn);
                boxes.put(movement, box);
                grid.add(box, 1 + turn.ordinal(), row);
            }
        }
    }

    private static Label header(String text) {
        var label = new Label(text);
        label.getStyleClass().add("editor-note");
        return label;
    }
}
