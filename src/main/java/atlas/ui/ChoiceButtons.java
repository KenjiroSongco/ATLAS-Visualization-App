package atlas.ui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;

/**
 * Buttons of which one is chosen and dark. They are radio buttons that look like the dashboard's toggles,
 * so a second click keeps the choice, the arrow keys change it and assistive technology knows about it.
 */
final class ChoiceButtons<T> {
    private final ToggleGroup group = new ToggleGroup();
    private final Map<T, RadioButton> buttons = new LinkedHashMap<>();
    private boolean updating;

    /**
     * Fills a pane with one button for each value.
     *
     * @param idPrefix gives the ids, such as "arm-NORTH"
     * @param spoken the names for assistive technology
     * @param onChoose called when the user chooses another value, but not by {@link #select}
     */
    ChoiceButtons(Pane parent, String idPrefix, List<T> values, Function<T, String> text,
            Function<T, String> spoken, Consumer<T> onChoose) {
        for (T value : values) {
            var button = new RadioButton(text.apply(value));
            button.setId(idPrefix + "-" + value);
            button.getStyleClass().setAll("toggle-button", "choice");
            button.setAccessibleText(spoken.apply(value));
            button.setMnemonicParsing(false);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setToggleGroup(group);
            HBox.setHgrow(button, Priority.ALWAYS);
            buttons.put(value, button);
            parent.getChildren().add(button);
        }
        // Not an action handler, which the arrow keys would not reach.
        group.selectedToggleProperty().addListener((property, was, now) -> {
            if (updating) return;
            buttons.forEach((value, button) -> {
                if (button == now) onChoose.accept(value);
            });
        });
    }

    /** Shows a choice, or none if it is null. */
    void select(T value) {
        updating = true;
        try {
            group.selectToggle(value == null ? null : buttons.get(value));
        } finally {
            updating = false;
        }
    }
}
