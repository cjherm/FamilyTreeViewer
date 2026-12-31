package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.EditDescription.MediaChange;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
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
import javafx.stage.Window;
import javafx.util.Duration;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/**
 * Window for playing an audio or video file and for linking the persons who appear in it
 * (without a time or spot). Formats JavaFX cannot play can be opened with the Windows
 * default program. Every change is an undo step of its own; with several files you can page
 * through them.
 */
class MediaPlayerWindow extends MediaWindow {

    private final ChronicleDocument document;

    private final StackPane mediaArea = new StackPane();
    private final Button playButton = new Button("▶");
    private final Slider timeSlider = new Slider();
    private final Label timeLabel = new Label("0:00 / 0:00");
    private final Slider volumeSlider = new Slider(0, 1, 0.8);
    private final HBox controls = new HBox(8);
    private final Button removeButton = new Button();

    private MediaPlayer player;
    private boolean updatingSlider;

    /**
     * @param items     the audio and video files to page through
     * @param index     the file shown first
     * @param persons   persons for the choice list (sorted)
     * @param onChanged called after every change
     */
    MediaPlayerWindow(Window owner, FamilyTree tree, ChronicleDocument document, List<MediaItem> items, int index,
                      Supplier<List<Person>> persons, Runnable onChanged) {
        super(owner, tree, items, index, persons, onChanged);
        this.document = document;

        Styles.style(mediaArea, "media-area");
        mediaArea.setMinSize(300, 200);

        Button add = addPersonButton(Texts.get("player.addPerson"), Texts.get("player.whoAppears"),
                p -> apply(personEdit(MediaChange.LINK, p.getId()),
                        current().withTag(MediaTag.withoutPosition(p.getId()))));
        Button external = new Button(Texts.get("player.openExternal"));
        external.setOnAction(e -> {
            pause();
            Browser.openFile(document.resolveMedia(current()));
        });
        removeButton.setOnAction(e -> {
            pause();
            String kind = typeName();
            removeCurrent(Texts.get("player.remove", kind), Texts.get("player.removeHeader", kind),
                    Texts.get("player.removeText"), this::disposePlayer);
        });

        BorderPane center = new BorderPane(mediaArea);
        center.setTop(topBar(removeButton, external));
        center.setBottom(controlBar());
        BorderPane root = new BorderPane(center);
        root.setRight(sidePanel(Texts.get("media.titleLabel"), Texts.get("player.whoAppears"), add,
                Texts.get("player.hint")));
        root.setBottom(bottomBar());
        stage.setScene(new Scene(root, 1100, 720));
        stage.setOnHiding(e -> {
            commitFields();
            disposePlayer();
        });

        loadCurrent();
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

    // --- Display ---------------------------------------------------------------

    @Override
    protected void loadCurrent() {
        disposePlayer();
        MediaItem current = current();
        showFrame(Texts.get("player.position", typeName(), media.index() + 1, media.size()));
        removeButton.setText(Texts.get("player.removeButton", typeName()));
        showFileInfo(FileInfo.text(current, document.resolveMedia(current), 0, 0));
        refresh();

        if (!MediaType.isPlayableInApp(current.file())) {
            showUnplayable(Texts.get("player.unsupportedFormat"));
            return;
        }
        Path path = document.resolveMedia(current);
        if (!PlayableFiles.needsAlias(current.file())) {
            startPlayer(current, path);
            return;
        }
        controls.setDisable(true); // until the film is ready, usually at once
        Background.run("film-link", "media", "Cannot prepare a film", () -> {
            Path alias = null;
            try {
                alias = PlayableFiles.alias(path, true).orElse(null);
            } finally {
                Path playable = alias;
                Platform.runLater(() -> filmReady(current, playable));
            }
        });
    }

    /** @param playable the film for the player, or {@code null} if it could not be prepared */
    private void filmReady(MediaItem film, Path playable) {
        // closed or paged on in the meantime (the item itself changes with its title and persons)
        if (!stage.isShowing() || current() == null || !current().file().equals(film.file()) || player != null) {
            return;
        }
        if (playable == null) {
            showUnplayable(Texts.get("player.playFailed"));
        } else {
            startPlayer(current(), playable);
        }
    }

    private void startPlayer(MediaItem current, Path path) {
        try {
            Media source = new Media(path.toUri().toString());
            player = new MediaPlayer(source);
        } catch (MediaException e) {
            Log.warn("media", "Cannot play a " + MediaType.extension(current.file()) + " file", e);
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

    /** The list of the linked persons. */
    @Override
    protected void refresh() {
        showPersons(Texts.get("player.noneLinked"), Texts.get("player.removeLink"),
                tag -> apply(personEdit(MediaChange.REMOVE_LINK, tag.personId()), current().withoutTag(tag)),
                tag -> null);
    }

    @Override
    protected String windowTitle(String title) {
        return Texts.get("player.title", typeName(), title);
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

    // --- Playing ---------------------------------------------------------------

    private void updateTime() {
        if (player == null) {
            return;
        }
        Duration now = player.getCurrentTime();
        updatingSlider = true;
        if (!timeSlider.isValueChanging()) {
            timeSlider.setValue(now.toSeconds());
        }
        updatingSlider = false;
        timeLabel.setText(PlayerTime.display(now, player.getMedia().getDuration()));
    }

    private void togglePlay() {
        if (player == null) {
            return;
        }
        if (player.getStatus() == MediaPlayer.Status.PLAYING) {
            player.pause();
            return;
        }
        if (PlayerTime.isAtEnd(player.getCurrentTime(), player.getMedia().getDuration())) {
            player.seek(Duration.ZERO);
        }
        player.play();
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

    /** "Audio" or "Video" for titles, buttons and undo descriptions. */
    private String typeName() {
        MediaItem item = current();
        return item == null ? Texts.get("export.mediumName") : MediaTiles.typeName(item.type());
    }
}
