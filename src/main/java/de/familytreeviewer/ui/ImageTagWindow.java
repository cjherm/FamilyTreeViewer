package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.ImageTag;
import de.familytreeviewer.model.Person;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Fenster zum Ansehen eines Bildes und Markieren von Personen darauf.
 * <ul>
 *   <li>Klick ins Bild: Person für diese Stelle wählen.</li>
 *   <li>Markierung ziehen: Stelle verschieben.</li>
 *   <li>Klick auf eine Markierung: andere Person wählen, als Porträt verwenden, entfernen oder
 *       zur Person springen.</li>
 * </ul>
 * Jede Änderung ist ein eigener Rückgängig-Schritt. Bei mehreren Bildern kann geblättert werden.
 */
public class ImageTagWindow {

    /** Legt einen Ausschnitt des Bildes als Porträt der Person fest (mit Zuschnitt-Dialog). */
    @FunctionalInterface
    interface PortraitChooser {
        void choose(Window owner, String personId, ChronikImage image);
    }

    private static final double MAX_UPSCALE = 3;

    private final Stage stage = new Stage();
    private final FamilyTree tree;
    private final ImageCache cache;
    private final Supplier<List<Person>> persons;
    private final Runnable onChanged;
    private final PortraitChooser portraitChooser;
    private final List<String> files;
    private int index;

    private final StackPane imageArea = new StackPane();
    private final Pane canvas = new Pane();
    private final ImageView imageView = new ImageView();
    private final Label errorLabel = new Label();
    private final TextField titleField = new TextField();
    private final VBox tagList = new VBox(6);
    private final Label positionLabel = new Label();
    private final Button previousButton = new Button("◀ Vorheriges");
    private final Button nextButton = new Button("Nächstes ▶");

    private Image image;
    private Person jumpTarget;

    /**
     * @param images    die Bilder, durch die geblättert werden kann
     * @param index     das zuerst angezeigte Bild
     * @param persons   Personen für die Auswahlliste (sortiert)
     * @param onChanged wird nach jeder Änderung aufgerufen
     * @param portraitChooser für „Als Porträt verwenden …“ im Menü einer Markierung
     */
    ImageTagWindow(Window owner, FamilyTree tree, ImageCache cache, List<ChronikImage> images, int index,
                   Supplier<List<Person>> persons, Runnable onChanged, PortraitChooser portraitChooser) {
        this.tree = tree;
        this.cache = cache;
        this.persons = persons;
        this.onChanged = onChanged;
        this.portraitChooser = portraitChooser;
        this.files = new ArrayList<>(images.stream().map(ChronikImage::file).toList());
        this.index = index;

        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);

        canvas.getChildren().add(imageView);
        canvas.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        imageView.setCursor(Cursor.CROSSHAIR);
        imageView.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                double x = e.getX() / imageView.getFitWidth();
                double y = e.getY() / imageView.getFitHeight();
                PersonPicker.show(imageView, e.getScreenX(), e.getScreenY(), "Wer ist hier zu sehen?",
                        persons.get(), p -> setTag(new ImageTag(p.getId(), x, y), null));
            }
        });
        errorLabel.setStyle("-fx-text-fill: white;");
        imageArea.getChildren().addAll(canvas, errorLabel);
        imageArea.setStyle("-fx-background-color: #2b2b2b;");
        imageArea.setMinSize(300, 200);
        imageArea.widthProperty().addListener((obs, o, n) -> relayout());
        imageArea.heightProperty().addListener((obs, o, n) -> relayout());

        BorderPane root = new BorderPane(imageArea);
        root.setRight(sidePanel());
        root.setBottom(bottomBar());
        stage.setScene(new Scene(root, 1100, 720));
        stage.setOnHiding(e -> commitTitle());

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

    private Node sidePanel() {
        titleField.setPromptText("Titel des Bildes");
        titleField.setOnAction(e -> commitTitle());
        titleField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                commitTitle();
            }
        });

        Button addWithoutPosition = new Button("Person ohne Stelle verknüpfen …");
        addWithoutPosition.setOnAction(e -> {
            var bounds = addWithoutPosition.localToScreen(addWithoutPosition.getBoundsInLocal());
            PersonPicker.show(addWithoutPosition, bounds.getMinX(), bounds.getMaxY(), "Person verknüpfen",
                    persons.get(), p -> {
                        if (!current().shows(p.getId())) {
                            setTag(ImageTag.withoutPosition(p.getId()), null);
                        }
                    });
        });

        Label hint = Styles.hint("Ins Bild klicken, um eine Stelle (z. B. ein Gesicht) mit einer Person "
                + "zu verknüpfen. Markierungen lassen sich mit der Maus verschieben; ein Klick darauf "
                + "öffnet weitere Möglichkeiten.");


        ScrollPane tagScroll = new ScrollPane(tagList);
        tagScroll.setFitToWidth(true);
        tagScroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(tagScroll, Priority.ALWAYS);

        VBox panel = new VBox(10,
                Styles.bold("Titel"), titleField,
                new Separator(),
                Styles.bold("Personen auf diesem Bild"), tagScroll, addWithoutPosition,
                new Separator(), hint);
        panel.setPadding(new Insets(12));
        panel.setPrefWidth(290);
        return panel;
    }

    private Node bottomBar() {
        previousButton.setOnAction(e -> show(index - 1));
        nextButton.setOnAction(e -> show(index + 1));

        Button removeButton = new Button("Bild entfernen …");
        removeButton.setOnAction(e -> removeImage());
        Button closeButton = new Button("Schließen");
        closeButton.setCancelButton(true);
        closeButton.setOnAction(e -> stage.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, previousButton, positionLabel, nextButton, spacer, removeButton, closeButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));
        return bar;
    }

    // --- Anzeige ---------------------------------------------------------------

    /** Das angezeigte Bild, oder {@code null}, wenn keines (mehr) da ist. */
    private ChronikImage current() {
        return files.isEmpty() ? null : tree.getChronikData().getImage(files.get(index));
    }

    private void show(int newIndex) {
        commitTitle();
        index = Math.max(0, Math.min(files.size() - 1, newIndex));
        loadCurrent();
    }

    private void loadCurrent() {
        ChronikImage current = current();
        image = cache.full(current);
        imageView.setImage(image);
        errorLabel.setText(image.isError() ? "Das Bild konnte nicht geladen werden." : "");
        titleField.setText(current.title() == null ? "" : current.title());
        stage.setTitle("Bild – " + (current.title() != null ? current.title() : "ohne Titel"));
        positionLabel.setText("Bild " + (index + 1) + " von " + files.size());
        previousButton.setDisable(index == 0);
        nextButton.setDisable(index >= files.size() - 1);
        refreshTags();
        Platform.runLater(this::relayout);
    }

    /** Skaliert das Bild auf den verfügbaren Platz und zeichnet die Markierungen neu. */
    private void relayout() {
        if (image == null || image.isError() || image.getWidth() <= 0) {
            return;
        }
        double availableWidth = imageArea.getWidth() - 20;
        double availableHeight = imageArea.getHeight() - 20;
        if (availableWidth <= 0 || availableHeight <= 0) {
            return;
        }
        double scale = Math.min(MAX_UPSCALE,
                Math.min(availableWidth / image.getWidth(), availableHeight / image.getHeight()));
        double w = image.getWidth() * scale;
        double h = image.getHeight() * scale;
        canvas.setPrefSize(w, h);
        imageView.setFitWidth(w);
        imageView.setFitHeight(h);
        drawMarkers(w, h);
    }

    private void drawMarkers(double w, double h) {
        canvas.getChildren().setAll(imageView);
        for (ImageTag tag : current().tags()) {
            if (tag.isPositioned()) {
                canvas.getChildren().add(new TagMarker(tag, personName(tag.personId()), w, h,
                        moved -> setTag(moved, tag),
                        e -> tagMenu(tag).show((Node) e.getSource(), e.getScreenX(), e.getScreenY())));
            }
        }
    }

    /** Menü einer Markierung: andere Person wählen, als Porträt verwenden, entfernen, zur Person springen. */
    private ContextMenu tagMenu(ImageTag tag) {
        MenuItem change = new MenuItem("Andere Person wählen …");
        change.setOnAction(e -> {
            var bounds = imageView.localToScreen(tag.x() * imageView.getFitWidth(), tag.y() * imageView.getFitHeight());
            PersonPicker.show(imageView, bounds.getX(), bounds.getY(), "Wer ist hier zu sehen?", persons.get(),
                    p -> setTag(new ImageTag(p.getId(), tag.x(), tag.y()), tag));
        });
        MenuItem portrait = new MenuItem("Als Porträt verwenden …");
        portrait.setDisable(tree.getPerson(tag.personId()) == null);
        portrait.setOnAction(e -> {
            commitTitle();
            portraitChooser.choose(stage, tag.personId(), current());
        });
        MenuItem remove = new MenuItem("Markierung entfernen");
        remove.setOnAction(e -> removeTag(tag));
        MenuItem jump = new MenuItem("Zu „" + personName(tag.personId()) + "“ springen");
        jump.setDisable(tree.getPerson(tag.personId()) == null);
        jump.setOnAction(e -> jumpTo(tree.getPerson(tag.personId())));
        return new ContextMenu(change, portrait, remove, jump);
    }

    /** Liste der markierten Personen mit Entfernen-Knopf. */
    private void refreshTags() {
        tagList.getChildren().clear();
        List<ImageTag> tags = current().tags();
        if (tags.isEmpty()) {
            tagList.getChildren().add(Styles.placeholder("Noch keine Person markiert."));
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
            VBox text = new VBox(link);
            if (!tag.isPositioned()) {
                text.getChildren().add(Styles.hint("ohne markierte Stelle"));
            }
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip("Markierung entfernen"));
            remove.setOnAction(e -> removeTag(tag));
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(6, text, spacer, remove);
            row.setAlignment(Pos.CENTER_LEFT);
            tagList.getChildren().add(row);
        }
    }

    // --- Änderungen -------------------------------------------------------------

    /**
     * Setzt eine Markierung. {@code replaced} wird dabei entfernt (Verschieben bzw. andere Person);
     * eine vorhandene Markierung derselben Person auf diesem Bild wird ersetzt.
     */
    private void setTag(ImageTag tag, ImageTag replaced) {
        ChronikImage image = current();
        ChronikImage updated = replaced == null ? image.withTag(tag) : image.withTagReplaced(replaced, tag);
        String name = "„" + personName(tag.personId()) + "“";
        String description;
        if (replaced == null) {
            description = name + (tag.isPositioned() ? " auf Bild markieren" : " mit Bild verknüpfen");
        } else if (replaced.personId().equals(tag.personId())) {
            description = "Markierung von " + name + " verschieben";
        } else {
            description = "Markierung ändern zu " + name;
        }
        apply(description, updated);
    }

    private void removeTag(ImageTag tag) {
        apply("Markierung „" + personName(tag.personId()) + "“ entfernen", current().withoutTag(tag));
    }

    private void commitTitle() {
        ChronikImage image = current();
        if (image == null) {
            return;
        }
        String title = titleField.getText().trim();
        String old = image.title() == null ? "" : image.title();
        if (!title.equals(old)) {
            apply("Bildtitel ändern", image.withTitle(title));
            stage.setTitle("Bild – " + (title.isEmpty() ? "ohne Titel" : title));
        }
    }

    private void apply(String description, ChronikImage updated) {
        if (tree.editImages(description, d -> d.replaceImage(updated))) {
            onChanged.run();
        }
        refreshTags();
        relayout();
    }

    private void removeImage() {
        ButtonType removeButton = Dialogs.button("Entfernen", ButtonBar.ButtonData.YES);
        ButtonType result = Dialogs.ask(stage, Alert.AlertType.CONFIRMATION, "Bild entfernen",
                "Bild aus der Chronik entfernen?",
                "Das Bild, alle seine Markierungen und die Porträts daraus werden aus der Chronik entfernt. "
                        + "Das lässt sich mit „Rückgängig“ wieder herstellen.",
                removeButton, Dialogs.cancelButton());
        if (result != removeButton) {
            return;
        }
        String file = files.get(index);
        if (tree.editImages("Bild entfernen", d -> d.removeImage(file))) {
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

    private String personName(String personId) {
        return PersonFormat.name(tree, personId);
    }
}
