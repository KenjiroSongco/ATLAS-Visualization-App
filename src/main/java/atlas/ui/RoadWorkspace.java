package atlas.ui;

import atlas.simulation.RoadScenario;
import atlas.ui.viewport.RoadPreviewPainter;
import atlas.ui.viewport.ViewportPainter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;

/**
 * The road editor's place in the dashboard: its controls on the left, a preview for the viewport and a
 * summary on the right. The views are loaded when the editor is first opened, and then only hidden, so
 * that they come back as they were.
 */
final class RoadWorkspace {
    enum Mode {
        /** A traffic demonstration or the running applied road is on screen, or the static intersection. */
        TRAFFIC,
        /** The draft is on screen with the editor. */
        EDITING,
        /** The editor is closed and the road that was applied last is on screen. */
        APPLIED
    }

    private final RoadEditorModel model = new RoadEditorModel();
    private final HBox workspace;
    private final HBox stageRow;
    private final Runnable onChange;
    private final Runnable onClose;
    private final Runnable onRun;
    private final Runnable onReturn;
    private Mode mode = Mode.TRAFFIC;
    private Node editorView;
    private Node summaryView;
    private RoadEditorController editor;
    private RoadSummaryController summary;

    /**
     * @param workspace gets the editor on its left
     * @param stageRow gets the summary on its right
     * @param onChange called whenever the mode or what the preview shows has changed
     * @param onClose called by the editor's Close button
     * @param onRun called by the button that plays the applied road, which there is one of then
     * @param onReturn called by the button that leads back to the demonstration
     */
    RoadWorkspace(HBox workspace, HBox stageRow, Runnable onChange, Runnable onClose, Runnable onRun,
            Runnable onReturn) {
        this.workspace = workspace;
        this.stageRow = stageRow;
        this.onChange = onChange;
        this.onClose = onClose;
        this.onRun = onRun;
        this.onReturn = onReturn;
    }

    Mode mode() {
        return mode;
    }

    RoadEditorModel model() {
        return model;
    }

    /** The checked road, phases and traffic for playback, or null if none have been applied. */
    RoadScenario applied() {
        return model.applied();
    }

    /** The editor, or null before it was first opened. */
    Node editorView() {
        return editorView;
    }

    void open() {
        load();
        change(Mode.EDITING);
    }

    /** Shows the applied road, or the traffic if there is none. Does nothing unless the editor is open. */
    void close() {
        if (mode == Mode.EDITING) change(model.applied() == null ? Mode.TRAFFIC : Mode.APPLIED);
    }

    /** Gives the screen back to the traffic. The draft and the applied road are kept. */
    void leave() {
        if (mode != Mode.TRAFFIC) change(Mode.TRAFFIC);
    }

    private void change(Mode mode) {
        this.mode = mode;
        refresh();
    }

    private void load() {
        if (editorView != null) return;
        try {
            var editorLoader = new FXMLLoader(AtlasApp.resource("road-editor.fxml"));
            editorView = editorLoader.load();
            editor = editorLoader.getController();
            var summaryLoader = new FXMLLoader(AtlasApp.resource("road-summary.fxml"));
            summaryView = summaryLoader.load();
            summary = summaryLoader.getController();
            var scroll = (ScrollPane) summaryLoader.getNamespace().get("roadSummaryScroll");
            scroll.focusTraversableProperty().bind(DashboardController.overflowing(scroll));
        } catch (IOException e) {
            throw new UncheckedIOException("The road editor did not load", e);
        }
        editor.connect(model, onClose);
        summary.setOnRun(onRun);
        summary.setOnReturn(onReturn);
        workspace.getChildren().add(0, editorView);
        stageRow.getChildren().add(summaryView);
        model.setOnChange(this::refresh);
    }

    private void refresh() {
        show(editorView, mode == Mode.EDITING);
        show(summaryView, mode != Mode.TRAFFIC);
        switch (mode) {
            case EDITING -> {
                editor.refresh();
                summary.show(model.draft(), model.check().phases(), model.problems(), model.status(), editingNote(),
                        model.isApplied());
            }
            case APPLIED -> summary.show(model.appliedDraft(), model.applied().phases(), List.of(),
                    "Applied road", "This is a preview. Run the road to see its traffic.", true);
            case TRAFFIC -> { }
        }
        onChange.run();
    }

    private String editingNote() {
        if (!model.canApply()) return "The preview shows your changes. They can be applied once this is fixed.";
        return model.isApplied() ? "The preview shows the applied road."
                : "The preview shows your changes. Apply them to keep this road and its traffic.";
    }

    private static void show(Node view, boolean shown) {
        view.setVisible(shown);
        view.setManaged(shown);
    }

    /** Draws the road on screen, with guide lines for the arm that is being edited. */
    ViewportPainter painter() {
        return mode == Mode.EDITING ? new RoadPreviewPainter(model.draft().road(), model.arm())
                : new RoadPreviewPainter(model.applied().road(), null);
    }
}
