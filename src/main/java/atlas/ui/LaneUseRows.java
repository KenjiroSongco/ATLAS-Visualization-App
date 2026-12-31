package atlas.ui;

import atlas.road.Approach;
import atlas.road.Connection;
import atlas.road.LaneUse;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import atlas.simulation.RoadNames;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.UnaryOperator;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

/**
 * The inbound lanes of the chosen arm. For every lane and turn there is a check box that permits it and a
 * list with the outbound lanes that it can lead to.
 */
final class LaneUseRows {
    private record Cell(int lane, Turn turn, CheckBox permitted, NumberBox target) {}

    private final Pane parent;
    private final RoadEditorModel model;
    private final List<Cell> cells = new ArrayList<>();
    /** The arm and the lane counts that the cells were made for. */
    private List<Object> madeFor = List.of();

    LaneUseRows(Pane parent, RoadEditorModel model) {
        this.parent = parent;
        this.model = model;
    }

    /** Makes new controls only if there have to be other ones, so that the focus stays where it is. */
    void refresh() {
        RoadLayout road = model.draft().road();
        Approach arm = model.arm();
        List<Object> needed = new ArrayList<>(List.of(arm, road.arm(arm).inboundLanes()));
        for (Turn turn : Turn.values()) needed.add(outboundLanes(road, arm, turn));
        if (!needed.equals(madeFor)) {
            madeFor = needed;
            make(road, arm);
        }

        Set<Connection> wrong = new HashSet<>();
        road.problems().forEach(problem -> wrong.addAll(problem.connections()));
        for (Cell cell : cells) {
            Integer target = road.arm(arm).inbound().get(cell.lane()).targets().get(cell.turn());
            cell.permitted().setSelected(target != null);
            cell.target().display(target, target != null, target != null
                    && wrong.contains(new Connection(new Movement(arm, cell.turn()), cell.lane(), target)));
        }
    }

    private static int outboundLanes(RoadLayout road, Approach arm, Turn turn) {
        return road.arm(turn.exit(arm)).outboundLanes();
    }

    private void make(RoadLayout road, Approach arm) {
        cells.clear();
        parent.getChildren().clear();
        int lanes = road.arm(arm).inboundLanes();
        for (int lane = 0; lane < lanes; lane++) {
            var heading = new Label(heading(lane, lanes));
            heading.getStyleClass().add("lane-heading");
            var grid = new GridPane();
            grid.getStyleClass().add("choice-grid");
            for (Turn turn : Turn.values()) {
                Cell cell = cell(road, arm, lane, turn);
                cells.add(cell);
                grid.add(cell.permitted(), turn.ordinal(), 0);
                grid.add(cell.target(), turn.ordinal(), 1);
                grid.getColumnConstraints().add(RoadEditorController.equalColumn(Turn.values().length));
            }
            var row = new VBox(heading, grid);
            row.getStyleClass().add("lane-row");
            parent.getChildren().add(row);
        }
    }

    private static String heading(int lane, int lanes) {
        String name = "Lane " + (lane + 1);
        if (lanes == 1) return name;
        if (lane == 0) return name + ", beside the centre line";
        return lane == lanes - 1 ? name + ", beside the curb" : name;
    }

    private Cell cell(RoadLayout road, Approach arm, int lane, Turn turn) {
        String name = RoadNames.of(arm) + " lane " + (lane + 1);
        String direction = turn == Turn.STRAIGHT ? "going straight"
                : "turning " + RoadNames.of(turn).toLowerCase(Locale.ROOT);
        var permitted = new CheckBox(RoadNames.of(turn));
        permitted.setId("permit-" + lane + "-" + turn);
        permitted.setMnemonicParsing(false);
        permitted.setAccessibleText("Permit " + direction + " from " + name);
        permitted.setOnAction(event -> change(arm, lane, use -> permitted.isSelected()
                ? use.with(turn, usualTarget(arm, lane, turn)) : use.without(turn)));

        var target = new NumberBox("Lane ", outboundLanes(road, arm, turn),
                "Outbound lane for " + name + " " + direction,
                chosen -> change(arm, lane, use -> use.with(turn, chosen)));
        target.setId("target-" + lane + "-" + turn);
        return new Cell(lane, turn, permitted, target);
    }

    private void change(Approach arm, int lane, UnaryOperator<LaneUse> change) {
        model.editRoad(road -> road.withLaneUse(arm, lane,
                change.apply(road.arm(arm).inbound().get(lane))));
    }

    /** Left turns lead to the lane beside the centre line, right turns to the one beside the curb. */
    private int usualTarget(Approach arm, int lane, Turn turn) {
        int last = outboundLanes(model.draft().road(), arm, turn) - 1;
        return switch (turn) {
            case LEFT -> 0;
            case STRAIGHT -> Math.min(lane, last);
            case RIGHT -> last;
        };
    }
}
