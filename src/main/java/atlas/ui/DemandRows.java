package atlas.ui;

import java.util.EnumMap;
import java.util.Map;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** One row for each number in a part of the demand, with its input and the place for advice about it. */
final class DemandRows {
    private record Row(TextField field, Label advice) {}

    private final RoadEditorModel model;
    private final Map<DemandField, Row> rows = new EnumMap<>(DemandField.class);
    private boolean refreshing;

    DemandRows(Pane parent, RoadEditorModel model, DemandField.Part part) {
        this.model = model;
        for (DemandField field : part.fields()) add(parent, field);
    }

    private void add(Pane parent, DemandField field) {
        var name = new Label(field.title());
        var input = new TextField();
        input.setId("demand-" + field);
        input.getStyleClass().add("dimension-field");
        name.setLabelFor(input);
        input.textProperty().addListener((property, was, text) -> {
            if (!refreshing) model.enterDemand(field, text);
        });

        var gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        var line = new HBox(name, gap, input);
        line.getStyleClass().add("dimension-row");
        var advice = new Label();
        advice.setId("demand-advice-" + field);
        advice.getStyleClass().add("problem");
        advice.setWrapText(true);
        var row = new VBox(line, advice);
        row.getStyleClass().add("vehicle-row");
        parent.getChildren().add(row);
        rows.put(field, new Row(input, advice));
    }

    /**
     * Leaves the text alone if it means the same number, so that typing is never interrupted. Another arm
     * brings back what was typed for it, even if that cannot be used.
     */
    void refresh() {
        rows.forEach((field, row) -> {
            String typed = model.unusableDemand(field);
            long value = field.of(model.draft(), model.arm());
            String text = row.field().getText();
            boolean upToDate = typed == null ? field.parse(text).orElse(-1) == value : typed.equals(text);
            if (!upToDate) {
                refreshing = true;
                try {
                    row.field().setText(typed == null ? String.valueOf(value) : typed);
                } finally {
                    refreshing = false;
                }
            }
            row.field().setAccessibleText(field.fullName(model.arm()));
            row.field().pseudoClassStateChanged(NumberBox.INVALID, typed != null);
            row.advice().setText(typed == null ? "" : field.advice(model.arm()));
            row.advice().setVisible(typed != null);
            row.advice().setManaged(typed != null);
        });
    }
}
