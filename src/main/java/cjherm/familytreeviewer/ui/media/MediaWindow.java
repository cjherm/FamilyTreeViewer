package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.chronicle.PhotoDate;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.EditDescription.MediaChange;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.GedcomDate;
import cjherm.familytreeviewer.model.MediaDetails;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.PlaceField;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.person.EditFields;
import cjherm.familytreeviewer.ui.person.PersonPicker;
import javafx.application.Platform;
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
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The frame shared by {@link ImageTagWindow} and {@link MediaPlayerWindow}: a modal window that pages through
 * media ({@link MediaList}), with title, date, place, description and the list of linked persons on the right, and
 * a strip with symbols above the medium ({@link #topBar}) and "previous / position / next … apply, apply & close, cancel" at
 * the bottom. Every change is an undo step of its own; closing the window or paging keeps what was typed (with an invalid date the window stays open). "Cancel"
 * takes back everything since the window was opened or "Apply" was clicked. "Jump to a person" closes the window and {@link #showAndWait()} returns
 * that person.
 * <p>
 * Subclasses build the centre, then call {@link #loadCurrent()} at the end of their constructor.
 */
abstract class MediaWindow {

    /** Turn symbols (Material Icons "rotate_left" and "rotate_right", Apache License 2.0), 24 × 24. */
    private static final String TURN_LEFT = "M7.11 8.53L5.7 7.11C4.8 8.27 4.24 9.61 4.07 11h2.02c.14-.87.49-1.72 "
            + "1.02-2.47zM6.09 13H4.07c.17 1.39.72 2.73 1.62 3.89l1.41-1.42c-.52-.75-.87-1.59-1.01-2.47z"
            + "m1.01 5.32c1.16.9 2.51 1.44 3.9 1.61V17.9c-.87-.15-1.71-.49-2.46-1.03L7.1 18.32z"
            + "M13 4.07V1L8.45 5.55 13 10V6.09c2.84.48 5 2.94 5 5.91s-2.16 5.43-5 5.91v2.02c3.95-.49 7-3.85 "
            + "7-7.93s-3.05-7.44-7-7.93z";
    private static final String TURN_RIGHT = "M15.55 5.55L11 1v3.07C7.06 4.56 4 7.92 4 12s3.05 7.44 7 7.93v-2.02"
            + "c-2.84-.48-5-2.94-5-5.91s2.16-5.43 5-5.91V10l4.55-4.45zM19.93 11c-.17-1.39-.72-2.73-1.62-3.89"
            + "l-1.42 1.42c.54.75.88 1.6 1.02 2.47h2.02zM13 17.9v2.02c1.39-.17 2.74-.71 3.9-1.61l-1.44-1.44"
            + "c-.75.54-1.59.89-2.46 1.03zm3.89-2.42l1.42 1.41c.9-1.16 1.45-2.5 1.62-3.89h-2.02"
            + "c-.14.87-.48 1.72-1.02 2.48z";

    protected final Stage stage = new Stage();
    protected final FamilyTree tree;
    protected final Supplier<List<Person>> persons;
    protected final MediaList media;

    private final Runnable onChanged;
    private final TextField titleField = new TextField();
    private final TextField dateField = new TextField();
    /** Offers the day the photo was taken according to its file, while no date is entered. */
    private final Hyperlink dateSuggestion = new Hyperlink();
    /** What {@link #dateSuggestion} offers (GEDCOM format), or {@code null}. */
    private String suggestedDate;
    /** Holds {@link #placeField}, which is a new one for every medium. */
    private final VBox placeBox = new VBox();
    private PlaceField placeField = new PlaceField(null, PlaceSuggestions.NONE);
    private final TextArea noteArea = new TextArea();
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
        stage.setOnCloseRequest(e -> {
            if (!commitFields()) {
                e.consume();
            }
        });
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

    /** Sets title and details, window title, position and paging buttons of the current medium; call from {@link #loadCurrent}. */
    protected final void showFrame(String positionText) {
        MediaItem current = current();
        showFields(current);
        stage.setTitle(windowTitle(MediaTiles.title(current)));
        positionLabel.setText(positionText);
        previousButton.setDisable(!media.hasPrevious());
        nextButton.setDisable(!media.hasNext());
        updateApply();
    }

    private void showFields(MediaItem item) {
        suggestedDate = null;
        titleField.setText(item == null || item.title() == null ? "" : item.title());
        MediaDetails details = item == null ? MediaDetails.NONE : item.details();
        dateField.setText(GedcomDateFormatter.format(details.date()));
        noteArea.setText(details.note() == null ? "" : details.note());
        noteArea.setScrollTop(0);
        placeField = new PlaceField(details.place(), PlaceSuggestions.of(tree));
        placeField.onTyped(this::updateApply);
        placeBox.getChildren().setAll(placeField);
        updateSuggestion();
    }

    /**
     * Reads in the background when the current photo was taken and offers that day below the date field, as long as
     * the field is empty. It is never filled in by itself: for a scan it may be the day of the scan.
     */
    protected final void suggestDate(Path file) {
        MediaItem item = current();
        if (item.details().date() != null) {
            return;
        }
        Background.run("Photo date", "media", "Reading the date of a photo failed", () -> {
            if (!Files.isRegularFile(file)) {
                return;
            }
            String date = PhotoDate.of(file, LocalDate.now()).map(GedcomDate::format).orElse(null);
            Platform.runLater(() -> {
                if (date != null && current() != null && current().file().equals(item.file())) {
                    suggestedDate = date;
                    dateSuggestion.setText(Texts.get("media.dateSuggestion", GedcomDateFormatter.format(date)));
                    updateSuggestion();
                }
            });
        });
    }

    private void updateSuggestion() {
        boolean shown = suggestedDate != null && dateField.getText().isBlank();
        dateSuggestion.setVisible(shown);
        dateSuggestion.setManaged(shown);
    }

    /** Date, place and description as typed. */
    private MediaDetails typedDetails() {
        return current().details().changedTo(EditFields.date(dateField, current().details().date()),
                placeField.getValue(), noteArea.getText());
    }

    /** Whether something is typed that is not taken over yet. */
    private boolean fieldsDiffer() {
        return current() != null
                && (media.titleDiffers(titleField.getText()) || !typedDetails().equals(current().details()));
    }

    /** Sets the line about the file ({@link FileInfo}). */
    protected final void showFileInfo(String text) {
        fileInfo.setText(text);
    }

    /** "Apply" is only available when there is something that "Cancel" would take back. */
    protected final void updateApply() {
        applyButton.setDisable(!tree.isChangedSince(checkpoint) && !fieldsDiffer());
    }

    /**
     * The strip above the medium: {@code actions} on the left, the waste bin on the right.
     *
     * @param windowEntry  entry of the manual about this window
     * @param removeButton shown as a waste bin; its text becomes the tooltip
     */
    protected static Node topBar(String windowEntry, Button removeButton, Node... actions) {
        removeButton.setGraphic(BookParts.icon(BookParts.TRASH));
        removeButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        Tooltip tooltip = new Tooltip();
        tooltip.textProperty().bind(removeButton.textProperty());
        removeButton.setTooltip(tooltip);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(6, actions);
        bar.getChildren().addAll(spacer, Help.button(windowEntry), Help.on(removeButton, "media-remove"));
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(10, 24, 0, 24));
        return Styles.style(bar, "media-top-bar");
    }

    /**
     * The panel on the right: title, date, place and description, the list of persons ({@link #showPersons}), the button that adds one and a
     * hint.
     */
    protected final Node sidePanel(String titlePrompt, String personsHeading, Node addButton, String hint) {
        titleField.setPromptText(titlePrompt);
        titleField.setOnAction(e -> commitFields());
        dateField.setOnAction(e -> commitFields());
        titleField.textProperty().addListener((obs, old, text) -> updateApply());
        dateField.setPromptText(Texts.get("media.datePrompt"));
        dateField.setTooltip(new Tooltip(Texts.get("personEdit.dateHint")));
        dateField.textProperty().addListener((obs, old, text) -> {
            updateApply();
            updateSuggestion();
        });
        dateSuggestion.setPadding(Insets.EMPTY);
        dateSuggestion.setWrapText(true);
        dateSuggestion.setMinHeight(Region.USE_PREF_SIZE);
        dateSuggestion.setTooltip(new Tooltip(Texts.get("media.dateSuggestionTooltip")));
        dateSuggestion.setOnAction(e -> {
            dateField.setText(GedcomDateFormatter.format(suggestedDate));
            commitFields();
            Log.info("media", "Date of the photo taken over from the file");
        });
        VBox dateCell = EditFields.dateCell(dateField,
                () -> current() == null ? null : current().details().date());
        noteArea.setPromptText(Texts.get("media.notePrompt"));
        noteArea.setWrapText(true);
        noteArea.setPrefRowCount(3);
        noteArea.setMinHeight(Region.USE_PREF_SIZE);
        noteArea.textProperty().addListener((obs, old, text) -> updateApply());
        for (Node field : List.of(titleField, dateField, placeBox, noteArea)) {
            field.focusWithinProperty().addListener((obs, was, focused) -> {
                if (!focused) {
                    commitFields(); // with an invalid date only its hint appears
                }
            });
        }

        ScrollPane scroll = new ScrollPane(personList);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Label hintLabel = Styles.hint(hint);
        hintLabel.setMinHeight(Region.USE_PREF_SIZE); // the list of persons gives way
        Label heading = Styles.label(personsHeading, "dialog-section");
        VBox panel = new VBox(10,
                Styles.label(Texts.get("media.titleLabel"), Styles.SECONDARY), titleField, fileInfo,
                field("personEdit.date", new VBox(2, dateCell, Help.on(dateSuggestion, "media-photo-date"))), field("media.placeLabel", placeBox),
                field("media.noteLabel", noteArea),
                new Separator(),
                heading, scroll, addButton,
                new Separator(), hintLabel);
        panel.setPadding(new Insets(18, 20, 14, 20));
        panel.setPrefWidth(290);
        Help.on(panel, "media-details");
        List.of(heading, scroll, addButton).forEach(node -> Help.on(node, "media-persons"));
        return panel;
    }

    private static VBox field(String labelKey, Node input) {
        return new VBox(4, Styles.label(Texts.get(labelKey), Styles.SECONDARY), input);
    }

    /** A button that lets the user pick a person and calls {@code add} if the person is not linked yet. */
    protected final Button addPersonButton(String text, String pickerTitle, Consumer<Person> add) {
        return pickButton(text, pickerTitle, () -> { }, p -> {
            if (!current().shows(p.getId())) {
                add.accept(p);
            }
        });
    }

    /**
     * A button that lets the user pick a person.
     *
     * @param before called on the click, before the list opens
     */
    protected final Button pickButton(String text, String pickerTitle, Runnable before, Consumer<Person> add) {
        Button button = new Button(text);
        button.setOnAction(e -> {
            before.run();
            var bounds = button.localToScreen(button.getBoundsInLocal());
            PersonPicker.show(button, bounds.getMinX(), bounds.getMaxY(), pickerTitle, persons.get(), add);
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
        closeButton.setOnAction(e -> {
            if (commitFields()) { // every other change is applied already
                stage.close();
            }
        });
        applyButton.setOnAction(e -> {
            if (!commitFields()) {
                return;
            }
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
        Help.on(bar, "media-apply");
        List.of(previousButton, positionLabel, nextButton).forEach(node -> Help.on(node, "media-paging"));
        return bar;
    }

    /** Takes back everything since the window was opened or "Apply" was clicked, and closes the window. */
    private void cancel() {
        boolean reverted = tree.revertMedia(checkpoint);
        showFields(current()); // closing takes over what is in the fields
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

    /** The button above the medium that turns it by 90°. */
    protected static Button turnButton(boolean right, Runnable turn) {
        String text = Texts.get(right ? "imageWindow.turnRight" : "imageWindow.turnLeft");
        Button button = new Button();
        button.setGraphic(BookParts.icon(right ? TURN_RIGHT : TURN_LEFT));
        button.setTooltip(new Tooltip(text));
        button.setAccessibleText(text);
        button.setOnAction(e -> turn.run());
        return Help.on(button, "media-turn");
    }

    /** Shows the current medium after it was turned. */
    protected void showTurned() {
        loadCurrent();
    }

    /** Turns the current image or video ({@link MediaList#turnCurrent}) and shows it again. */
    protected final void turnCurrent(int turns, double width, double height) {
        if (!commitFields()) {
            return;
        }
        if (media.turnCurrent(turns, width, height)) {
            showTurned(); // first, so the image is already loading while the main window is updated
            onChanged.run();
        }
    }

    /**
     * Takes over what was typed: title and details, one undo step each.
     *
     * @return {@code false} if the date is not valid: its hint is shown and the details are not taken over
     */
    protected final boolean commitFields() {
        commitTitle();
        if (!fieldsDiffer()) {
            return true;
        }
        if (!EditFields.checkDate(dateField)) {
            return false;
        }
        apply(EditDescription.Media.of(MediaChange.DETAILS, current().type()), current().withDetails(typedDetails()));
        return true;
    }

    private void commitTitle() {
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
        if (person != null && commitFields()) {
            jumpTarget = person;
            stage.close();
        }
    }

    private void show(int newIndex) {
        if (!commitFields()) {
            return;
        }
        media.moveTo(newIndex);
        loadCurrent();
    }
}
