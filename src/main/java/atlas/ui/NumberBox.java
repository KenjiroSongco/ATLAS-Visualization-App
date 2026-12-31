package atlas.ui;

import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import javafx.css.PseudoClass;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

/** A drop-down list of things that count from 0 inside the program and from 1 on screen. */
final class NumberBox extends ComboBox<Integer> {
    static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

    private boolean updating;

    /**
     * @param prefix stands before each number
     * @param spoken the name for assistive technology
     * @param onChoose gets the index that the user chooses. Not called by {@link #display}.
     */
    NumberBox(String prefix, int count, String spoken, IntConsumer onChoose) {
        getStyleClass().add("number-box");
        setMaxWidth(Double.MAX_VALUE);
        setAccessibleText(spoken);
        getItems().setAll(IntStream.range(0, count).boxed().toList());
        setConverter(new StringConverter<>() {
            @Override public String toString(Integer index) {
                return index == null ? "" : prefix + (index + 1);
            }

            @Override public Integer fromString(String text) {
                throw new UnsupportedOperationException("Not editable");
            }
        });
        setOnAction(event -> {
            if (!updating && getValue() != null) onChoose.accept(getValue());
        });
    }

    /**
     * @param index null for none. May be one that is not in the list, which is shown as well.
     * @param usable whether there is anything to choose
     */
    void display(Integer index, boolean usable, boolean invalid) {
        updating = true;
        try {
            setValue(index);
        } finally {
            updating = false;
        }
        setDisable(!usable);
        pseudoClassStateChanged(INVALID, invalid);
    }
}
