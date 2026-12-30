package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.EditDescription.MediaChange;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.person.PersonPicker;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The frame shared by {@link ImageTagWindow} and {@link MediaPlayerWindow}: a modal window that pages through
 * media ({@link MediaList}), with the title field and the list of linked persons on the right, and
 * a strip with symbols above the medium ({@link #topBar}) and "previous / position / next … apply, apply & close, cancel" at
 * the bottom. Every change is an undo step of its own; closing the window or paging keeps a changed title. "Cancel"
 * takes back everything since the window was opened or "Apply" was clicked. "Jump to a person" closes the window and {@link #showAndWait()} returns
 * that person.
 * <p>
 * Subclasses build the centre, then call {@link #loadCurrent()} at the end of their constructor.
 */
abstract class MediaWindow {

    protected final Stage stage = new Stage();
    protected final FamilyTree tree;
    protected final Supplier<List<Person>> persons;
    protected final MediaList media;

    private final Runnable onChanged;
    private final TextField titleField = new TextField();
    private final VBox personList = new VBox(6);
    private final Label positionLabel = new Label();
    private final Button previousButton = new Button(Texts.get("media.previous"));
    private final Button nextButton = new Button(Texts.get("media.next"));
    private final Button applyButton = new Button(Texts.get("common.apply"));
    private final Label fileInfo = Styles.hint("");
    /** What "Cancel" goes back to. */
    private FamilyTree.MediaCheckpoint checkpoint;
    private Person jumpTarget;

    /**
     * @param items     the media to page through
     * @param index     the medium shown first
     * @param persons   persons for the choice list (sorted)
     * @param onChanged called after every change
     */
    MediaWindow(Window owner, FamilyTree tree, List<MediaItem> items, int index, Supplier<List<Person>> persons,
                Runnable onChanged) {
        this.tree = tree;
        this.persons = persons;
        this.onChanged = onChanged;
        this.media = new MediaList(tree, items, index);
        this.checkpoint = tree.mediaCheckpoint();
        // no button: the space bar would click it
        stage.setOnShown(e -> stage.getScene().getRoot().requestFocus());
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
    }

    /**
     * Shows the window and waits until it is closed.
     *
     * @return the person to jump to, or {@code null}
     */
    Person showAndWait() {
        stage.showAndWait();
        return jumpTarget;
    }

    // --- For the subclasses ----------------------------------------------------------

    /** Shows the current medium: everything of it, after opening, paging or removing another one. */
    protected abstract void loadCurrent();

    /** Updates what shows the current medium's tags and title after a change. */
    protected abstract void refresh();

    /** The window title for a medium with this (shown) title. */
    protected abstract String windowTitle(String title);


    /** The shown medium, or {@code null} if there is none (any more). */
    protected final MediaItem current() {
        return media.current();
    }

    protected final String personName(String personId) {
        return PersonFormat.name(tree, personId);
    }

    /** Undo description of a change of the current medium that concerns a person. */
    protected final EditDescription.Media personEdit(MediaChange change, String personId) {
        return EditDescription.Media.ofPerson(change, personId, tree.getPerson(personId), current().type());
    }

    /** Sets title, window title, position and paging buttons of the current medium; call from {@link #loadCurrent}. */
    protected final void showFrame(String positionText) {
        MediaItem current = current();
        titleField.setText(current.title() == null ? "" : current.title());
        stage.setTitle(windowTitle(MediaTiles.title(current)));
        positionLabel.setText(positionText);
        previousButton.setDisable(!media.hasPrevious());
        nextButton.setDisable(!media.hasNext());
        updateApply();
    }

    /** Sets the line about the file ({@link FileInfo}). */
    protected final void showFileInfo(String text) {
        fileInfo.setText(text);
    }

    /** "Apply" is only available when there is something that "Cancel" would take back. */
    protected final void updateApply() {
        applyButton.setDisable(!tree.isChangedSince(checkpoint) && !media.titleDiffers(titleField.getText()));
    }

    /**
     * The strip above the medium: {@code actions} on the left, the waste bin on the right.
     *
     * @param removeButton shown as a waste bin; its text becomes the tooltip
     */
    protected static Node topBar(Button removeButton, Node... actions) {
        removeButton.setGraphic(BookParts.icon(BookParts.TRASH));
        removeButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        Tooltip tooltip = new Tooltip();
        tooltip.textProperty().bind(removeButton.textProperty());
        removeButton.setTooltip(tooltip);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(6, actions);
        bar.getChildren().addAll(spacer, removeButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 24, 0, 24));
        return Styles.style(bar, "media-top-bar");
    }

    /**
     * The panel on the right: title, the list of persons ({@link #showPersons}), the button that adds one and a
     * hint.
     */
    protected final Node sidePanel(String titlePrompt, String personsHeading, Button addButton, String hint) {
        titleField.setPromptText(titlePrompt);
        titleField.setOnAction(e -> commitTitle());
        titleField.textProperty().addListener((obs, old, text) -> updateApply());
        titleField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                commitTitle();
            }
        });

        ScrollPane scroll = new ScrollPane(personList);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox panel = new VBox(10,
                Styles.label(Texts.get("media.titleLabel"), Styles.SECONDARY), titleField, fileInfo,
                new Separator(),
                Styles.label(personsHeading, "dialog-section"), scroll, addButton,
                new Separator(), Styles.hint(hint));
        panel.setPadding(new Insets(18, 20, 14, 20));
        panel.setPrefWidth(290);
        return panel;
    }

    /** A button that lets the user pick a person and calls {@code add} if the person is not linked yet. */
    protected final Button addPersonButton(String text, String pickerTitle, Consumer<Person> add) {
        Button button = new Button(text);
        button.setOnAction(e -> {
            var bounds = button.localToScreen(button.getBoundsInLocal());
            PersonPicker.show(button, bounds.getMinX(), bounds.getMaxY(), pickerTitle, persons.get(), p -> {
                if (!current().shows(p.getId())) {
                    add.accept(p);
                }
            });
        });
        return button;
    }

    /**
     * Fills the list of linked persons: each one a link (jumps to the person) with a remove button.
     *
     * @param emptyText     shown if nobody is linked
     * @param removeTooltip tooltip of the remove buttons
     * @param remove        removes a tag
     * @param note          extra line below a person's name, or {@code null} for none
     */
    protected final void showPersons(String emptyText, String removeTooltip, Consumer<MediaTag> remove,
                                     Function<MediaTag, String> note) {
        personList.getChildren().clear();
        List<MediaTag> tags = current().tags();
        if (tags.isEmpty()) {
            personList.getChildren().add(Styles.placeholder(emptyText));
            return;
        }
        for (MediaTag tag : tags) {
            Person person = tree.getPerson(tag.personId());
            Hyperlink link = new Hyperlink(personName(tag.personId()));
            link.setPadding(Insets.EMPTY);
            link.setWrapText(true);
            link.setDisable(person == null);
            link.setTooltip(new Tooltip(Texts.get("media.jumpToPerson")));
            link.setOnAction(e -> jumpTo(person));
            VBox text = new VBox(link);
            String extra = note.apply(tag);
            if (extra != null) {
                text.getChildren().add(Styles.hint(extra));
            }
            Button removeButton = new Button("✕");
            removeButton.setTooltip(new Tooltip(removeTooltip));
            removeButton.setOnAction(e -> remove.accept(tag));
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(6, text, spacer, removeButton);
            row.setAlignment(Pos.CENTER_LEFT);
            personList.getChildren().add(row);
        }
    }

    /** The bar at the bottom: paging on the left; "Apply", "Apply & Close" and "Cancel" on the right. */
    protected final Node bottomBar() {
        previousButton.setOnAction(e -> show(media.index() - 1));
        nextButton.setOnAction(e -> show(media.index() + 1));
        Button closeButton = new Button(Texts.get("media.applyAndClose"));
        closeButton.setCancelButton(true); // Esc keeps the changes, like closing the window
        closeButton.setOnAction(e -> stage.close()); // every change is applied already, closing keeps the title
        applyButton.setOnAction(e -> {
            commitTitle();
            checkpoint = tree.mediaCheckpoint();
            updateApply();
        });
        Button cancelButton = new Button(Texts.get("common.cancel"));
        cancelButton.setTooltip(new Tooltip(Texts.get("media.cancelTooltip")));
        cancelButton.setOnAction(e -> cancel());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, previousButton, positionLabel, nextButton, spacer, applyButton, closeButton,
                cancelButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 14, 10, 14));
        Styles.style(bar, "media-bar");
        return bar;
    }

    /** Takes back everything since the window was opened or "Apply" was clicked, and closes the window. */
    private void cancel() {
        boolean reverted = tree.revertMedia(checkpoint);
        MediaItem current = current();
        titleField.setText(current == null || current.title() == null ? "" : current.title()); // closing keeps the title
        stage.close();
        if (reverted) {
            Log.info("media", "Changes in the media window taken back");
            onChanged.run();
        }
    }

    /** Replaces the current medium by {@code updated} as one undo step and updates the window. */
    protected final void apply(EditDescription.Media description, MediaItem updated) {
        if (media.replace(description, updated)) {
            onChanged.run();
        }
        refresh();
        updateApply();
    }

    /** Turns the current image ({@link MediaList#turnCurrent}) and shows it again. */
    protected final void turnCurrent(int turns, double width, double height) {
        commitTitle();
        if (media.turnCurrent(turns, width, height)) {
            loadCurrent(); // first, so the image is already loading while the main window is updated
            onChanged.run();
        }
    }

    /** Takes over a changed title (one undo step). */
    protected final void commitTitle() {
        String title = titleField.getText().trim();
        if (media.titleDiffers(title)) {
            apply(EditDescription.Media.of(MediaChange.TITLE, current().type()), current().withTitle(title));
            stage.setTitle(windowTitle(title.isEmpty() ? Texts.get("media.untitled") : title));
        }
    }

    /**
     * Asks and then removes the current medium from the chronicle (one undo step); closes the window if it was the
     * last one.
     *
     * @param beforeRemove called after the user agreed, right before removing (e.g. to release the file)
     */
    protected final void removeCurrent(String title, String header, String text, Runnable beforeRemove) {
        ButtonType removeButton = Dialogs.dangerButton(Texts.get("common.remove"), ButtonBar.ButtonData.YES);
        ButtonType cancel = Dialogs.cancelButton();
        ButtonType result = Dialogs.askSafely(stage, Alert.AlertType.CONFIRMATION, title, header, text,
                cancel, removeButton, cancel);
        if (result != removeButton) {
            return;
        }
        beforeRemove.run();
        if (media.removeCurrent()) {
            onChanged.run();
        }
        if (media.isEmpty()) {
            stage.close();
        } else {
            loadCurrent(); // not show(): the title field still holds the removed one's title
        }
    }

    /** Closes the window and lets {@link #showAndWait()} return the person (nothing if {@code null}). */
    protected final void jumpTo(Person person) {
        if (person != null) {
            commitTitle();
            jumpTarget = person;
            stage.close();
        }
    }

    private void show(int newIndex) {
        commitTitle();
        media.moveTo(newIndex);
        loadCurrent();
    }
}
