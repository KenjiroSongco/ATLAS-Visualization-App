package atlas.ui;

import java.util.ArrayList;
import java.util.List;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * A table of texts that change often. Labels are kept and only their text changes, so a refresh neither
 * moves the scroll position nor makes new nodes. Rows that are not needed are hidden.
 */
final class AnalyticsTable {
    enum Kind { TEXT, NUMBER, WRAPPED }

    /** Numbers are aligned to the right. Wrapped texts take the width that the others leave. */
    record Column(String header, Kind kind) {}

    private record Row(Region line, List<Label> cells) {}

    private static final double LEAST_WRAPPED_WIDTH = 140;

    private final GridPane grid;
    private final List<Column> columns;
    private final List<Row> rows = new ArrayList<>();

    AnalyticsTable(GridPane grid, Column... columns) {
        this.grid = grid;
        this.columns = List.of(columns);
        boolean wraps = this.columns.stream().anyMatch(column -> column.kind() == Kind.WRAPPED);
        for (int i = 0; i < columns.length; i++) {
            Kind kind = columns[i].kind();
            var constraints = new ColumnConstraints();
            constraints.setHalignment(kind == Kind.NUMBER ? HPos.RIGHT : HPos.LEFT);
            constraints.setHgrow(!wraps || kind == Kind.WRAPPED ? Priority.ALWAYS : Priority.NEVER);
            if (kind == Kind.WRAPPED) {
                constraints.setMinWidth(LEAST_WRAPPED_WIDTH);
                constraints.setPrefWidth(LEAST_WRAPPED_WIDTH);
            }
            grid.getColumnConstraints().add(constraints);
            grid.add(label(columns[i].header(), "analytics-column", false), i, 0);
        }
    }

    static Column text(String header) {
        return new Column(header, Kind.TEXT);
    }

    static Column number(String header) {
        return new Column(header, Kind.NUMBER);
    }

    static Column wrapped(String header) {
        return new Column(header, Kind.WRAPPED);
    }

    private static Label label(String text, String styleClass, boolean wraps) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setWrapText(wraps);
        if (wraps) label.setMinHeight(Region.USE_PREF_SIZE);
        else label.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setValignment(label, VPos.TOP);
        return label;
    }

    /** @param texts for each row one text per column */
    void show(List<List<String>> texts) {
        while (rows.size() < texts.size()) addRow();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            boolean used = i < texts.size();
            show(row.line(), used);
            for (int column = 0; column < columns.size(); column++) {
                Label cell = row.cells().get(column);
                show(cell, used);
                if (used) cell.setText(texts.get(i).get(column));
            }
        }
    }

    private void addRow() {
        int place = rows.size() + 1; // below the headers
        var line = new Region();
        line.getStyleClass().add("analytics-row");
        grid.add(line, 0, place, columns.size(), 1);
        List<Label> cells = new ArrayList<>();
        for (int i = 0; i < columns.size(); i++) {
            Label cell = label("", "analytics-cell", columns.get(i).kind() == Kind.WRAPPED);
            grid.add(cell, i, place);
            cells.add(cell);
        }
        rows.add(new Row(line, cells));
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
