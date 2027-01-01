package atlas.ui;

import java.util.Locale;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

/** Two buttons that leaf through a long list, and a label that says which part of it is shown. */
final class Pager {
    /** Entries on one page. */
    static final int SIZE = 10;

    private final Label range;
    private final Button previous;
    private final Button next;
    private int offset;

    /** @param onMove called when the user has chosen another page */
    Pager(Label range, Button previous, Button next, Runnable onMove) {
        this.range = range;
        this.previous = previous;
        this.next = next;
        previous.setOnAction(event -> move(-SIZE, onMove));
        next.setOnAction(event -> move(SIZE, onMove));
    }

    private void move(int by, Runnable onMove) {
        offset = Math.max(0, offset + by);
        onMove.run();
    }

    void reset() {
        offset = 0;
    }

    /** Shows the place in a list that may have become shorter, and returns where the page begins. */
    int show(int total) {
        if (offset >= total) offset = total == 0 ? 0 : (total - 1) / SIZE * SIZE;
        range.setText(total == 0 ? "None" : String.format(Locale.ROOT, "%,d–%,d of %,d",
                offset + 1, Math.min(offset + SIZE, total), total));
        enable(previous, offset > 0, next, offset + SIZE < total);
        return offset;
    }

    /** Hands the focus on before the button that has it is disabled, or the keyboard would lose its place. */
    private static void enable(Button previous, boolean hasPrevious, Button next, boolean hasNext) {
        if (hasPrevious) previous.setDisable(false);
        if (hasNext) next.setDisable(false);
        if (!hasPrevious && hasNext && ownsFocus(previous)) next.requestFocus();
        if (!hasNext && hasPrevious && ownsFocus(next)) previous.requestFocus();
        previous.setDisable(!hasPrevious);
        next.setDisable(!hasNext);
    }

    /** Also while another window is in front, when isFocused() is false. */
    private static boolean ownsFocus(Button button) {
        return button.getScene() != null && button.getScene().getFocusOwner() == button;
    }
}
