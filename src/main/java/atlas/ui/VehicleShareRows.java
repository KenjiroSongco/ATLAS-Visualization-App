package atlas.ui;

import atlas.simulation.VehicleType;
import java.util.EnumMap;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** One row for each type of vehicle, with what it is like and an input for its share of the traffic. */
final class VehicleShareRows {
    private record Row(TextField field, Label advice) {}

    private final RoadEditorModel model;
    private final Map<VehicleType, Row> rows = new EnumMap<>(VehicleType.class);
    private boolean refreshing;

    VehicleShareRows(Pane parent, RoadEditorModel model) {
        this.model = model;
        for (VehicleType type : VehicleType.values()) add(parent, type);
    }

    private void add(Pane parent, VehicleType type) {
        var name = new Label(type.title());
        var field = new TextField();
        field.setId("share-" + type);
        field.getStyleClass().add("dimension-field");
        field.setAccessibleText("Share of " + type.plural() + " in percent");
        field.setAccessibleHelp(description(type));
        name.setLabelFor(field);
        field.textProperty().addListener((property, was, text) -> {
            if (!refreshing) model.enterShare(type, text);
        });

        var gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        var input = new HBox(name, gap, field);
        input.getStyleClass().add("dimension-row");
        var advice = wrapping("problem");
        advice.setId("share-advice-" + type);
        var about = wrapping("editor-note");
        about.setText(description(type));
        var row = new VBox(input, about, advice);
        row.getStyleClass().add("vehicle-row");
        parent.getChildren().add(row);
        rows.put(type, new Row(field, advice));
    }

    private static Label wrapping(String styleClass) {
        var label = new Label();
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        return label;
    }

    /** Such as "4.4 × 1.78 m, up to 47 km/h, 2.1 m/s²". */
    static String description(VehicleType type) {
        return RoadDimension.format(type.length()) + " × " + RoadDimension.format(type.width()) + " m, up to "
                + Math.round(type.topSpeed() * 3.6) + " km/h, " + RoadDimension.format(type.acceleration()) + " m/s²";
    }

    /** Leaves the text alone if it means the same number, so that typing is never interrupted. */
    void refresh() {
        rows.forEach((type, row) -> {
            String problem = model.shareProblem(type);
            int percent = model.draft().shares().getOrDefault(type, 0);
            if (problem == null && RoadEditorModel.parseShare(row.field().getText()).orElse(-1) != percent) {
                refreshing = true;
                try {
                    row.field().setText(String.valueOf(percent));
                } finally {
                    refreshing = false;
                }
            }
            row.field().pseudoClassStateChanged(NumberBox.INVALID, problem != null);
            row.advice().setText(problem == null ? "" : problem);
            show(row.advice(), problem != null);
        });
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
