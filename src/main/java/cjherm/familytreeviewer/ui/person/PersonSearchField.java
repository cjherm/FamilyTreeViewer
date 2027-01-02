package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.stage.Popup;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Search field "Person suchen…" with a magnifier in the toolbar of the main window. While
 * typing, matching persons appear in a drop-down list (same search and display as in the
 * person list). Choose by click or with ↑/↓ and Enter (Enter without a selection takes the
 * first match); Esc closes the list.
 */
public final class PersonSearchField extends TextField {

    private static final int MAX_SUGGESTIONS = 12;
    private static final int VISIBLE_ROWS = 8;
    private static final double ROW_HEIGHT = 26;

    private final Supplier<List<Person>> persons;
    private final Consumer<Person> onChoose;
    private final ListView<Person> suggestions = new ListView<>();
    private final Popup popup = new Popup();

    /**
     * @param persons  all persons in list order
     * @param onChoose called with the chosen person
     */
    public PersonSearchField(Supplier<List<Person>> persons, Consumer<Person> onChoose) {
        this.persons = persons;
        this.onChoose = onChoose;
        setPromptText(Texts.get("search.prompt"));
        setPrefColumnCount(22);
        Styles.style(this, "person-search");

        suggestions.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Person person, boolean empty) {
                super.updateItem(person, empty);
                setText(empty || person == null ? null : PersonFormat.listEntry(person));
            }
        });
        suggestions.setFocusTraversable(false);
        suggestions.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && suggestions.getSelectionModel().getSelectedItem() != null) {
                choose(suggestions.getSelectionModel().getSelectedItem());
            }
        });
        popup.getContent().add(suggestions);
        popup.setAutoHide(true);

        textProperty().addListener((obs, old, text) -> update(text));
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
        focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) {
                popup.hide();
            }
        });
    }

    /** Magnifier (Material Icons "search", Apache License 2.0). */
    private static final String SEARCH_ICON = "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3"
            + "S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0"
            + "C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z";

    /** The field with the magnifier on the left inside it (the text starts to its right, see {@code .person-search}). */
    public Node withIcon() {
        return withSearchIcon(this);
    }

    /** Any text field with the magnifier on the left inside it (the field needs room for it, see app.css). */
    public static Node withSearchIcon(TextField field) {
        SVGPath magnifier = Styles.style(new SVGPath(), "search-icon");
        magnifier.setContent(SEARCH_ICON);
        magnifier.setScaleX(0.75);
        magnifier.setScaleY(0.75);
        Group icon = new Group(magnifier);
        icon.setMouseTransparent(true); // clicks go into the field
        StackPane box = new StackPane(field, icon);
        StackPane.setAlignment(icon, Pos.CENTER_LEFT);
        StackPane.setMargin(icon, new Insets(0, 0, 0, 5));
        return box;
    }

    private void update(String text) {
        if (text == null || text.isBlank()) {
            popup.hide();
            return;
        }
        List<Person> matches = persons.get().stream()
                .filter(p -> PersonFormat.matches(p, text))
                .limit(MAX_SUGGESTIONS)
                .toList();
        if (matches.isEmpty()) {
            suggestions.getItems().setAll();
            suggestions.setPlaceholder(Styles.placeholder(Texts.get("search.nothingFound")));
        } else {
            suggestions.getItems().setAll(matches);
        }
        int rows = Math.max(1, Math.min(VISIBLE_ROWS, matches.size()));
        suggestions.setPrefHeight(rows * ROW_HEIGHT + 4);
        suggestions.setPrefWidth(Math.max(getWidth(), 280));
        if (!popup.isShowing() && getScene() != null) {
            Bounds bounds = localToScreen(getBoundsInLocal());
            popup.show(this, bounds.getMinX(), bounds.getMaxY());
        }
    }

    private void handleKey(KeyEvent e) {
        var selection = suggestions.getSelectionModel();
        switch (e.getCode()) {
            case DOWN -> {
                if (popup.isShowing() && !suggestions.getItems().isEmpty()) {
                    selection.select(Math.min(selection.getSelectedIndex() + 1, suggestions.getItems().size() - 1));
                    suggestions.scrollTo(selection.getSelectedIndex());
                }
                e.consume();
            }
            case UP -> {
                if (popup.isShowing() && selection.getSelectedIndex() > 0) {
                    selection.select(selection.getSelectedIndex() - 1);
                    suggestions.scrollTo(selection.getSelectedIndex());
                }
                e.consume();
            }
            case ENTER -> {
                if (popup.isShowing() && !suggestions.getItems().isEmpty()) {
                    Person person = selection.getSelectedItem();
                    choose(person != null ? person : suggestions.getItems().get(0));
                }
                e.consume();
            }
            case ESCAPE -> {
                if (popup.isShowing()) {
                    popup.hide();
                } else {
                    clear();
                }
                e.consume();
            }
            default -> {
            }
        }
    }

    private void choose(Person person) {
        popup.hide();
        clear();
        onChoose.accept(person);
    }
}
