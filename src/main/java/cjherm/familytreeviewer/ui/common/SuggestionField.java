package cjherm.familytreeviewer.ui.common;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Bounds;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Popup;

import java.util.List;
import java.util.function.Function;

/**
 * Text field that offers suggestions while typing, without pushing them (user's wish): a small list appears below
 * the field, but nothing is filled in on its own. A suggestion is taken only by clicking it or by choosing it with
 * ↓/↑ and Enter; typing on or leaving the field keeps exactly what was typed. Enter without a chosen suggestion
 * and Esc with the list closed reach the dialog as usual (default button / cancel).
 *
 * @param <T> what is suggested, e.g. a name or a person
 */
public class SuggestionField<T> extends TextField {

    private static final int VISIBLE_ROWS = 8;
    private static final double ROW_HEIGHT = 26;
    private double minListWidth = 160;

    private final Function<String, List<T>> suggestionsFor;
    private final Function<T, String> fieldText;
    private final ListView<T> list = new ListView<>();
    private final Popup popup = new Popup();
    private final ObjectProperty<T> chosen = new SimpleObjectProperty<>();
    /** Set while the text is changed by choosing a suggestion, so the list does not open again. */
    private boolean choosing;

    /** Suggestions shown and taken over as they are (e.g. names). */
    public static SuggestionField<String> ofText(Function<String, List<String>> suggestionsFor) {
        return new SuggestionField<>(suggestionsFor, Function.identity(), Function.identity());
    }

    /**
     * @param suggestionsFor the suggestions for the typed text (empty list: none, the list stays closed)
     * @param listText       how a suggestion is shown in the list
     * @param fieldText      the text put into the field when a suggestion is chosen
     */
    public SuggestionField(Function<String, List<T>> suggestionsFor, Function<T, String> listText,
                           Function<T, String> fieldText) {
        this.suggestionsFor = suggestionsFor;
        this.fieldText = fieldText;
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : listText.apply(item));
            }
        });
        list.setFocusTraversable(false);
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && list.getSelectionModel().getSelectedItem() != null) {
                choose(list.getSelectionModel().getSelectedItem());
            }
        });
        popup.getContent().add(list);
        popup.setAutoHide(true);

        textProperty().addListener((obs, old, text) -> {
            if (choosing) {
                return;
            }
            chosen.set(null); // typed on: no longer the chosen suggestion
            if (isFocused()) { // only typing opens the list, not setting the initial value
                update(text);
            }
        });
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) {
                popup.hide();
            }
        });
    }

    /**
     * Also opens the list with a click into the field, like a dropdown.
     *
     * @param listWidth least width of the list, for suggestions longer than the field
     */
    public void openOnClick(double listWidth) {
        minListWidth = listWidth;
        addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && !popup.isShowing()) {
                update(getText());
            }
        });
    }

    /** The suggestion taken over, or {@code null} while the text was typed (or changed after choosing). */
    public ReadOnlyObjectProperty<T> chosenProperty() {
        return chosen;
    }

    public T getChosen() {
        return chosen.get();
    }

    /** Shows {@code value} as if it had been chosen. */
    public void setChosen(T value) {
        choose(value);
    }

    /** Puts back a text and the suggestion it came from (or {@code null}), without opening the list (undo). */
    public void restore(String text, T value) {
        popup.hide();
        choosing = true;
        try {
            setText(text);
            chosen.set(value);
        } finally {
            choosing = false;
        }
    }

    private void update(String text) {
        List<T> suggestions = suggestionsFor.apply(text);
        if (suggestions.isEmpty()) {
            popup.hide();
            return;
        }
        list.getItems().setAll(suggestions);
        list.getSelectionModel().clearSelection();
        list.setPrefHeight(Math.min(VISIBLE_ROWS, suggestions.size()) * ROW_HEIGHT + 4);
        list.setPrefWidth(Math.max(getWidth(), minListWidth));
        if (!popup.isShowing() && getScene() != null) {
            Bounds bounds = localToScreen(getBoundsInLocal());
            popup.show(this, bounds.getMinX(), bounds.getMaxY());
        }
    }

    private void handleKey(KeyEvent e) {
        var selection = list.getSelectionModel();
        switch (e.getCode()) {
            case DOWN -> {
                if (!popup.isShowing()) {
                    update(getText()); // ↓ also opens the list
                } else {
                    selection.select(Math.min(selection.getSelectedIndex() + 1, list.getItems().size() - 1));
                    list.scrollTo(selection.getSelectedIndex());
                }
                e.consume();
            }
            case UP -> {
                if (popup.isShowing()) {
                    if (selection.getSelectedIndex() > 0) {
                        selection.select(selection.getSelectedIndex() - 1);
                    } else {
                        selection.clearSelection(); // back to the typed text
                    }
                    e.consume();
                }
            }
            case ENTER -> {
                // only a suggestion chosen with the arrow keys is taken; otherwise Enter goes on to the dialog
                if (popup.isShowing() && selection.getSelectedItem() != null) {
                    choose(selection.getSelectedItem());
                    e.consume();
                } else {
                    popup.hide();
                }
            }
            case ESCAPE -> {
                if (popup.isShowing()) {
                    popup.hide();
                    e.consume(); // closes only the list, not the dialog
                }
            }
            case TAB -> popup.hide();
            default -> {
            }
        }
    }

    private void choose(T suggestion) {
        popup.hide();
        choosing = true;
        try {
            String text = fieldText.apply(suggestion);
            setText(text);
            positionCaret(text.length());
            chosen.set(suggestion);
        } finally {
            choosing = false;
        }
    }
}
