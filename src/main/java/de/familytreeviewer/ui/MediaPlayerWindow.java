package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.ImageTag;
import de.familytreeviewer.model.MediaType;
import de.familytreeviewer.model.Person;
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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Fenster zum Abspielen einer Audio- oder Videodatei und zum Verknüpfen der Personen, die darin
 * vorkommen (ohne Zeitpunkt oder Stelle). Formate, die JavaFX nicht abspielen kann, lassen sich mit
 * dem Standardprogramm von Windows öffnen. Jede Änderung ist ein eigener Rückgängig-Schritt; bei
 * mehreren Dateien kann geblättert werden.
 */
class MediaPlayerWindow {

    private final Stage stage = new Stage();
    private final FamilyTree tree;
    private final ChronikDocument document;
    private final Supplier<List<Person>> persons;
    private final Runnable onChanged;
    private final List<String> files;
    private int index;

    private final StackPane mediaArea = new StackPane();
    private final Button playButton = new Button("▶");
    private final Slider timeSlider = new Slider();
    private final Label timeLabel = new Label("0:00 / 0:00");
    private final Slider volumeSlider = new Slider(0, 1, 0.8);
    private final HBox controls = new HBox(8);
    private final TextField titleField = new TextField();
    private final VBox personList = new VBox(6);
    private final Label positionLabel = new Label();
    private final Button previousButton = new Button("◀ Vorheriges");
    private final Button nextButton = new Button("Nächstes ▶");
    private final Button removeButton = new Button();

    private MediaPlayer player;
    private boolean updatingSlider;
    private Person jumpTarget;

    /**
     * @param media     die Audio- und Videodateien, durch die geblättert werden kann
     * @param index     die zuerst angezeigte Datei
     * @param persons   Personen für die Auswahlliste (sortiert)
     * @param onChanged wird nach jeder Änderung aufgerufen
     */
    MediaPlayerWindow(Window owner, FamilyTree tree, ChronikDocument document, List<ChronikImage> media, int index,
                      Supplier<List<Person>> persons, Runnable onChanged) {
        this.tree = tree;
        this.document = document;
        this.persons = persons;
        this.onChanged = onChanged;
        this.files = new ArrayList<>(media.stream().map(ChronikImage::file).toList());
        this.index = index;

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
     * Zeigt das Fenster und wartet, bis es geschlossen wird.
     *
     * @return die Person, zu der gesprungen werden soll, oder {@code null}
     */
    Person showAndWait() {
        stage.showAndWait();
        return jumpTarget;
    }

    // --- Aufbau ---------------------------------------------------------------

    private Node controlBar() {
        playButton.setMinWidth(44);
        playButton.setTooltip(new Tooltip("Abspielen / Pause"));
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
        volumeSlider.setTooltip(new Tooltip("Lautstärke"));
        volumeSlider.valueProperty().addListener((obs, old, value) -> {
            if (player != null) {
                player.setVolume(value.doubleValue());
            }
        });
        controls.getChildren().setAll(playButton, timeSlider, timeLabel, new Label("Lautstärke"), volumeSlider);
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.setPadding(new Insets(8, 12, 8, 12));
        return controls;
    }

    private Node sidePanel() {
        titleField.setPromptText("Titel");
        titleField.setOnAction(e -> commitTitle());
        titleField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                commitTitle();
            }
        });

        Button add = new Button("Person hinzufügen …");
        add.setOnAction(e -> {
            var bounds = add.localToScreen(add.getBoundsInLocal());
            PersonPicker.show(add, bounds.getMinX(), bounds.getMaxY(), "Wer kommt vor?", persons.get(), p -> {
                if (!current().shows(p.getId())) {
                    apply("„" + personName(p.getId()) + "“ mit " + typeName() + " verknüpfen",
                            current().withTag(ImageTag.withoutPosition(p.getId())));
                }
            });
        });

        ScrollPane scroll = new ScrollPane(personList);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox panel = new VBox(10,
                Styles.bold("Titel"), titleField,
                new Separator(),
                Styles.bold("Wer kommt vor?"), scroll, add,
                new Separator(),
                Styles.hint("Hier werden alle Personen verknüpft, die in der Aufnahme vorkommen – "
                        + "ohne Zeitpunkt."));
        panel.setPadding(new Insets(12));
        panel.setPrefWidth(290);
        return panel;
    }

    private Node bottomBar() {
        previousButton.setOnAction(e -> show(index - 1));
        nextButton.setOnAction(e -> show(index + 1));
        Button external = new Button("Mit Standardprogramm öffnen");
        external.setOnAction(e -> {
            pause();
            Browser.openFile(document.resolveImage(current()));
        });
        removeButton.setOnAction(e -> removeCurrent());
        Button close = new Button("Schließen");
        close.setCancelButton(true);
        close.setOnAction(e -> stage.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, previousButton, positionLabel, nextButton, spacer, external, removeButton, close);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));
        return bar;
    }

    // --- Anzeige ---------------------------------------------------------------

    private ChronikImage current() {
        return files.isEmpty() ? null : tree.getChronikData().getImage(files.get(index));
    }

    private void show(int newIndex) {
        commitTitle();
        index = Math.max(0, Math.min(files.size() - 1, newIndex));
        loadCurrent();
    }

    private void loadCurrent() {
        disposePlayer();
        ChronikImage current = current();
        titleField.setText(current.title() == null ? "" : current.title());
        stage.setTitle(typeName() + " – " + MediaTiles.title(current));
        positionLabel.setText(typeName() + " " + (index + 1) + " von " + files.size());
        previousButton.setDisable(index == 0);
        nextButton.setDisable(index >= files.size() - 1);
        removeButton.setText(typeName() + " entfernen …");
        refreshPersons();

        if (!MediaType.isPlayableInApp(current.file())) {
            showUnplayable("Dieses Format kann die App nicht selbst abspielen.");
            return;
        }
        try {
            Media media = new Media(document.resolveImage(current).toUri().toString());
            player = new MediaPlayer(media);
        } catch (MediaException e) {
            showUnplayable("Die Datei konnte nicht abgespielt werden.");
            return;
        }
        player.setVolume(volumeSlider.getValue());
        player.setOnError(() -> showUnplayable("Die Datei konnte nicht abgespielt werden."));
        player.setOnReady(() -> {
            timeSlider.setMax(Math.max(0.1, player.getMedia().getDuration().toSeconds()));
            updateTime();
        });
        player.currentTimeProperty().addListener((obs, old, time) -> updateTime());
        player.statusProperty().addListener((obs, old, status) ->
                playButton.setText(status == MediaPlayer.Status.PLAYING ? "❚❚" : "▶"));
        player.setOnEndOfMedia(() -> {
            player.pause();
            player.seek(Duration.ZERO);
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

    /** Großes Symbol mit Titel (für Audio und nicht abspielbare Dateien). */
    private Node symbolView(ChronikImage item) {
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
        Label text = Styles.style(new Label(reason + "\nMit „Mit Standardprogramm öffnen“ lässt sie sich "
                + "im passenden Programm von Windows abspielen."), "media-area-text");
        text.setWrapText(true);
        text.setMaxWidth(460);
        Button external = new Button("Mit Standardprogramm öffnen");
        external.setOnAction(e -> Browser.openFile(document.resolveImage(current())));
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

    /** „1:05“ bzw. „1:02:05“. */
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
        } else {
            player.play();
        }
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

    /** Liste der verknüpften Personen mit Entfernen-Knopf. */
    private void refreshPersons() {
        personList.getChildren().clear();
        List<ImageTag> tags = current().tags();
        if (tags.isEmpty()) {
            personList.getChildren().add(Styles.placeholder("Noch keine Person verknüpft."));
            return;
        }
        for (ImageTag tag : tags) {
            Person person = tree.getPerson(tag.personId());
            Hyperlink link = new Hyperlink(personName(tag.personId()));
            link.setPadding(Insets.EMPTY);
            link.setWrapText(true);
            link.setDisable(person == null);
            link.setTooltip(new Tooltip("Zu dieser Person springen"));
            link.setOnAction(e -> jumpTo(person));
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip("Verknüpfung entfernen"));
            remove.setOnAction(e -> apply("Verknüpfung „" + personName(tag.personId()) + "“ entfernen",
                    current().withoutTag(tag)));
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(6, link, spacer, remove);
            row.setAlignment(Pos.CENTER_LEFT);
            personList.getChildren().add(row);
        }
    }

    // --- Änderungen -------------------------------------------------------------

    private void commitTitle() {
        ChronikImage item = current();
        if (item == null) {
            return;
        }
        String title = titleField.getText().trim();
        String old = item.title() == null ? "" : item.title();
        if (!title.equals(old)) {
            apply("Titel ändern", item.withTitle(title));
            stage.setTitle(typeName() + " – " + (title.isEmpty() ? "ohne Titel" : title));
        }
    }

    private void apply(String description, ChronikImage updated) {
        if (tree.editImages(description, d -> d.replaceImage(updated))) {
            onChanged.run();
        }
        refreshPersons();
    }

    private void removeCurrent() {
        pause();
        String kind = typeName();
        ButtonType remove = Dialogs.button("Entfernen", ButtonBar.ButtonData.YES);
        ButtonType result = Dialogs.ask(stage, Alert.AlertType.CONFIRMATION, kind + " entfernen",
                kind + " aus der Chronik entfernen?",
                "Die Datei und alle Verknüpfungen mit Personen werden aus der Chronik entfernt. "
                        + "Das lässt sich mit „Rückgängig“ wieder herstellen.",
                remove, Dialogs.cancelButton());
        if (result != remove) {
            return;
        }
        String file = files.get(index);
        disposePlayer();
        if (tree.editImages(kind + " entfernen", d -> d.removeImage(file))) {
            onChanged.run();
        }
        files.remove(index);
        if (files.isEmpty()) {
            stage.close();
        } else {
            show(Math.min(index, files.size() - 1));
        }
    }

    private void jumpTo(Person person) {
        if (person != null) {
            commitTitle();
            jumpTarget = person;
            stage.close();
        }
    }

    /** „Audio“ bzw. „Video“ für Titel, Knöpfe und Rückgängig-Beschreibungen. */
    private String typeName() {
        ChronikImage item = current();
        return item == null ? "Medium" : MediaTiles.typeName(item.type());
    }

    private String personName(String personId) {
        return PersonFormat.name(tree, personId);
    }
}
