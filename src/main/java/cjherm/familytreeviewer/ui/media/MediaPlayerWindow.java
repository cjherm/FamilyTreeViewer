package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.person.PersonPicker;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaException;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.List;
import java.util.function.Supplier;

/**
 * Window for playing an audio or video file and for linking the persons who appear in it
 * (without a time or spot). Formats JavaFX cannot play can be opened with the Windows
 * default program. Every change is an undo step of its own; with several files you can page
 * through them.
 */
class MediaPlayerWindow {

    private final Stage stage = new Stage();
    private final FamilyTree tree;
    private final ChronicleDocument document;
    private final Supplier<List<Person>> persons;
    private final Runnable onChanged;
    private final MediaList media;

    private final StackPane mediaArea = new StackPane();
    private final Button playButton = new Button("▶");
    private final Slider timeSlider = new Slider();
    private final Label timeLabel = new Label("0:00 / 0:00");
    private final Slider volumeSlider = new Slider(0, 1, 0.8);
    private final HBox controls = new HBox(8);
    private final TextField titleField = new TextField();
    private final VBox personList = new VBox(6);
    private final Label positionLabel = new Label();
    private final Button previousButton = new Button(Texts.get("media.previous"));
    private final Button nextButton = new Button(Texts.get("media.next"));
    private final Button removeButton = new Button();

    private MediaPlayer player;
    private boolean updatingSlider;
    private Person jumpTarget;

    /**
     * @param items     the audio and video files to page through
     * @param index     the file shown first
     * @param persons   persons for the choice list (sorted)
     * @param onChanged called after every change
     */
    MediaPlayerWindow(Window owner, FamilyTree tree, ChronicleDocument document, List<MediaItem> items, int index,
                      Supplier<List<Person>> persons, Runnable onChanged) {
        this.tree = tree;
        this.document = document;
        this.persons = persons;
        this.onChanged = onChanged;
        this.media = new MediaList(tree, items, index);

        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);

        Styles.style(mediaArea, "media-area");
        mediaArea.setMinSize(300, 200);

        BorderPane center = new BorderPane(mediaArea);
        center.setBottom(controlBar());
        BorderPane root = new BorderPane(center);
        root.setRight(sidePanel());
        root.setBottom(bottomBar());
        stage.setScene(new Scene(root, 1100, 720));
        stage.setOnHiding(e -> {
            commitTitle();
            disposePlayer();
        });

        loadCurrent();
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

    // --- Layout ---------------------------------------------------------------

    private Node controlBar() {
        playButton.setMinWidth(44);
        playButton.setTooltip(new Tooltip(Texts.get("player.playPause")));
        playButton.setOnAction(e -> togglePlay());
        timeSlider.setMin(0);
        HBox.setHgrow(timeSlider, Priority.ALWAYS);
        timeSlider.valueProperty().addListener((obs, old, value) -> {
            if (!updatingSlider && player != null) {
                player.seek(Duration.seconds(value.doubleValue()));
            }
        });
        timeLabel.setMinWidth(Region.USE_PREF_SIZE);
        volumeSlider.setPrefWidth(100);
        volumeSlider.setTooltip(new Tooltip(Texts.get("player.volume")));
        volumeSlider.valueProperty().addListener((obs, old, value) -> {
            if (player != null) {
                player.setVolume(value.doubleValue());
            }
        });
        controls.getChildren().setAll(playButton, timeSlider, timeLabel, new Label(Texts.get("player.volume")),
                volumeSlider);
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.setPadding(new Insets(8, 12, 8, 12));
        return controls;
    }

    private Node sidePanel() {
        titleField.setPromptText(Texts.get("media.titleLabel"));
        titleField.setOnAction(e -> commitTitle());
        titleField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                commitTitle();
            }
        });

        Button add = new Button(Texts.get("player.addPerson"));
        add.setOnAction(e -> {
            var bounds = add.localToScreen(add.getBoundsInLocal());
            PersonPicker.show(add, bounds.getMinX(), bounds.getMaxY(), Texts.get("player.whoAppears"), persons.get(), p -> {
                if (!current().shows(p.getId())) {
                    apply(Texts.get("undo.linkWithMedia", personName(p.getId()), typeName()),
                            current().withTag(MediaTag.withoutPosition(p.getId())));
                }
            });
        });

        ScrollPane scroll = new ScrollPane(personList);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox panel = new VBox(10,
                Styles.bold(Texts.get("media.titleLabel")), titleField,
                new Separator(),
                Styles.bold(Texts.get("player.whoAppears")), scroll, add,
                new Separator(),
                Styles.hint(Texts.get("player.hint")));
        panel.setPadding(new Insets(12));
        panel.setPrefWidth(290);
        return panel;
    }

    private Node bottomBar() {
        previousButton.setOnAction(e -> show(media.index() - 1));
        nextButton.setOnAction(e -> show(media.index() + 1));
        Button external = new Button(Texts.get("player.openExternal"));
        external.setOnAction(e -> {
            pause();
            Browser.openFile(document.resolveMedia(current()));
        });
        removeButton.setOnAction(e -> removeCurrent());
        Button close = new Button(Texts.get("common.close"));
        close.setCancelButton(true);
        close.setOnAction(e -> stage.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, previousButton, positionLabel, nextButton, spacer, external, removeButton, close);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));
        return bar;
    }

    // --- Display ---------------------------------------------------------------

    private MediaItem current() {
        return media.current();
    }

    private void show(int newIndex) {
        commitTitle();
        media.moveTo(newIndex);
        loadCurrent();
    }

    private void loadCurrent() {
        disposePlayer();
        MediaItem current = current();
        titleField.setText(current.title() == null ? "" : current.title());
        stage.setTitle(Texts.get("player.title", typeName(), MediaTiles.title(current)));
        positionLabel.setText(Texts.get("player.position", typeName(), media.index() + 1, media.size()));
        previousButton.setDisable(!media.hasPrevious());
        nextButton.setDisable(!media.hasNext());
        removeButton.setText(Texts.get("player.removeButton", typeName()));
        refreshPersons();

        if (!MediaType.isPlayableInApp(current.file())) {
            showUnplayable(Texts.get("player.unsupportedFormat"));
            return;
        }
        try {
            Media media = new Media(document.resolveMedia(current).toUri().toString());
            player = new MediaPlayer(media);
        } catch (MediaException e) {
            Log.warn("media", "Cannot play " + current.file(), e);
            showUnplayable(Texts.get("player.playFailed"));
            return;
        }
        player.setVolume(volumeSlider.getValue());
        player.setOnError(() -> showUnplayable(Texts.get("player.playFailed")));
        player.setOnReady(() -> {
            timeSlider.setMax(Math.max(0.1, player.getMedia().getDuration().toSeconds()));
            updateTime();
        });
        player.currentTimeProperty().addListener((obs, old, time) -> updateTime());
        player.statusProperty().addListener((obs, old, status) -> {
            playButton.setText(status == MediaPlayer.Status.PLAYING ? "❚❚" : "▶");
            updateTime();
        });
        // Back to the start first, then pause: pausing at the very end doesn't change the status (the button kept
        // showing "pause"), and stop() ignores later seeks, so play would continue at the end.
        player.setOnEndOfMedia(() -> {
            player.seek(Duration.ZERO);
            player.pause();
        });
        controls.setDisable(false);
        playButton.setText("▶");

        if (current.type() == MediaType.VIDEO) {
            MediaView view = new MediaView(player);
            view.setPreserveRatio(true);
            view.fitWidthProperty().bind(mediaArea.widthProperty().subtract(20));
            view.fitHeightProperty().bind(mediaArea.heightProperty().subtract(20));
            mediaArea.getChildren().setAll(view);
        } else {
            mediaArea.getChildren().setAll(symbolView(current));
        }
    }

    /** Large symbol with title (for audio and unplayable files). */
    private Node symbolView(MediaItem item) {
        Label symbol = Styles.style(new Label(MediaTiles.symbol(item.type())), "media-area-symbol");
        Label title = Styles.style(new Label(MediaTiles.title(item)), "media-area-text");
        title.setWrapText(true);
        VBox box = new VBox(10, symbol, title);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    private void showUnplayable(String reason) {
        disposePlayer();
        controls.setDisable(true);
        timeLabel.setText("0:00 / 0:00");
        Label text = Styles.style(new Label(Texts.get("player.unplayable", reason)), "media-area-text");
        text.setWrapText(true);
        text.setMaxWidth(460);
        Button external = new Button(Texts.get("player.openExternal"));
        external.setOnAction(e -> Browser.openFile(document.resolveMedia(current())));
        VBox box = new VBox(12, symbolView(current()), text, external);
        box.setAlignment(Pos.CENTER);
        mediaArea.getChildren().setAll(box);
    }

    private void updateTime() {
        if (player == null) {
            return;
        }
        Duration now = player.getCurrentTime();
        Duration total = player.getMedia().getDuration();
        updatingSlider = true;
        if (!timeSlider.isValueChanging()) {
            timeSlider.setValue(now.toSeconds());
        }
        updatingSlider = false;
        timeLabel.setText(format(now) + " / " + (total == null || total.isUnknown() ? "?" : format(total)));
    }

    /** "1:05" or "1:02:05". */
    static String format(Duration duration) {
        long seconds = Math.max(0, Math.round(duration.toSeconds()));
        long h = seconds / 3600;
        long m = seconds / 60 % 60;
        long s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    private void togglePlay() {
        if (player == null) {
            return;
        }
        if (player.getStatus() == MediaPlayer.Status.PLAYING) {
            player.pause();
            return;
        }
        if (isAtEnd()) {
            // playing from the very end reports no end of media and leaves the player "playing" at the end
            player.seek(Duration.ZERO);
        }
        player.play();
    }

    private boolean isAtEnd() {
        Duration total = player.getMedia().getDuration();
        return total != null && !total.isUnknown() && !total.isIndefinite()
                && player.getCurrentTime().greaterThanOrEqualTo(total.subtract(Duration.millis(200)));
    }

    private void pause() {
        if (player != null) {
            player.pause();
        }
    }

    private void disposePlayer() {
        if (player != null) {
            player.stop();
            player.dispose();
            player = null;
        }
        mediaArea.getChildren().clear();
    }

    /** List of the linked persons with a remove button. */
    private void refreshPersons() {
        personList.getChildren().clear();
        List<MediaTag> tags = current().tags();
        if (tags.isEmpty()) {
            personList.getChildren().add(Styles.placeholder(Texts.get("player.noneLinked")));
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
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip(Texts.get("player.removeLink")));
            remove.setOnAction(e -> apply(Texts.get("undo.removeLink", personName(tag.personId())),
                    current().withoutTag(tag)));
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(6, link, spacer, remove);
            row.setAlignment(Pos.CENTER_LEFT);
            personList.getChildren().add(row);
        }
    }

    // --- Changes -------------------------------------------------------------

    private void commitTitle() {
        String title = titleField.getText().trim();
        if (media.titleDiffers(title)) {
            apply(Texts.get("undo.mediaTitle"), current().withTitle(title));
            stage.setTitle(Texts.get("player.title", typeName(), title.isEmpty() ? Texts.get("media.untitled") : title));
        }
    }

    private void apply(String description, MediaItem updated) {
        if (media.replace(description, updated)) {
            onChanged.run();
        }
        refreshPersons();
    }

    private void removeCurrent() {
        pause();
        String kind = typeName();
        ButtonType remove = Dialogs.button(Texts.get("common.remove"), ButtonBar.ButtonData.YES);
        ButtonType result = Dialogs.ask(stage, Alert.AlertType.CONFIRMATION, Texts.get("player.remove", kind),
                Texts.get("player.removeHeader", kind), Texts.get("player.removeText"),
                remove, Dialogs.cancelButton());
        if (result != remove) {
            return;
        }
        disposePlayer();
        if (media.removeCurrent(Texts.get("player.remove", kind))) {
            onChanged.run();
        }
        if (media.isEmpty()) {
            stage.close();
        } else {
            loadCurrent(); // not show(): the title field still holds the removed one's title
        }
    }

    private void jumpTo(Person person) {
        if (person != null) {
            commitTitle();
            jumpTarget = person;
            stage.close();
        }
    }

    /** "Audio" or "Video" for titles, buttons and undo descriptions. */
    private String typeName() {
        MediaItem item = current();
        return item == null ? Texts.get("export.mediumName") : MediaTiles.typeName(item.type());
    }

    private String personName(String personId) {
        return PersonFormat.name(tree, personId);
    }
}
