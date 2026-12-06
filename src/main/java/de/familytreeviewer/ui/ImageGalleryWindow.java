package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Übersicht über alle Bilder der Chronik – auch solche ohne markierte Personen.
 * Ein Klick öffnet das Bild zum Markieren.
 */
public class ImageGalleryWindow {

    private static final double THUMB_SIZE = 150;

    private final Stage stage = new Stage();
    private final FamilyTree tree;
    private final ImageCache cache;
    private final BiFunction<List<ChronikImage>, Integer, Person> openImages;
    private final Function<Window, Person> addImages;
    private final FlowPane tiles = new FlowPane(12, 12);
    private final Label countLabel = new Label();
    private Person jumpTarget;

    /**
     * @param openImages öffnet Bilder (Liste, Startindex) und liefert ggf. eine Person, zu der
     *                   gesprungen werden soll
     * @param addImages  fügt Bilder hinzu (Besitzerfenster) und liefert ggf. eine Sprung-Person
     */
    ImageGalleryWindow(Window owner, FamilyTree tree, ImageCache cache,
                       BiFunction<List<ChronikImage>, Integer, Person> openImages,
                       Function<Window, Person> addImages) {
        this.tree = tree;
        this.cache = cache;
        this.openImages = openImages;
        this.addImages = addImages;

        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Alle Bilder");

        Button addButton = new Button("Bild/er hinzufügen …");
        addButton.setOnAction(e -> handleJump(addImages.apply(stage)));
        Button closeButton = new Button("Schließen");
        closeButton.setCancelButton(true);
        closeButton.setOnAction(e -> stage.close());

        HBox top = new HBox(12, addButton, countLabel);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(10));
        HBox bottom = new HBox(closeButton);
        bottom.setAlignment(Pos.CENTER_RIGHT);
        bottom.setPadding(new Insets(10));

        tiles.setPadding(new Insets(12));
        ScrollPane scroll = new ScrollPane(tiles);
        scroll.setFitToWidth(true);

        BorderPane root = new BorderPane(scroll);
        root.setTop(top);
        root.setBottom(bottom);
        stage.setScene(new Scene(root, 900, 650));
        refresh();
    }

    /** @return die Person, zu der gesprungen werden soll, oder {@code null} */
    Person showAndWait() {
        stage.showAndWait();
        return jumpTarget;
    }

    private void refresh() {
        List<ChronikImage> images = tree.getChronikData().getImages();
        countLabel.setText(images.size() == 1 ? "1 Bild" : images.size() + " Bilder");
        tiles.getChildren().clear();
        if (images.isEmpty()) {
            Label none = new Label("Noch keine Bilder in dieser Chronik.");
            none.setStyle("-fx-text-fill: #999; -fx-font-style: italic;");
            tiles.getChildren().add(none);
        }
        for (int i = 0; i < images.size(); i++) {
            tiles.getChildren().add(tile(images, i));
        }
    }

    private Node tile(List<ChronikImage> images, int index) {
        ChronikImage image = images.get(index);
        ImageView view = new ImageView(cache.thumbnail(image, THUMB_SIZE));
        view.setFitWidth(THUMB_SIZE);
        view.setFitHeight(THUMB_SIZE);
        view.setPreserveRatio(true);
        StackPane frame = new StackPane(view);
        frame.setPrefSize(THUMB_SIZE, THUMB_SIZE);

        Label title = new Label(image.title() != null ? image.title() : "ohne Titel");
        title.setMaxWidth(THUMB_SIZE);
        int count = image.tags().size();
        Label tags = new Label(count == 0 ? "keine Person markiert"
                : count == 1 ? "1 Person" : count + " Personen");
        tags.setStyle(count == 0 ? "-fx-text-fill: #c62828; -fx-font-size: 11px;"
                : "-fx-text-fill: #666; -fx-font-size: 11px;");

        VBox tile = new VBox(4, frame, title, tags);
        tile.setPadding(new Insets(6));
        tile.setCursor(Cursor.HAND);
        tile.setStyle("-fx-border-color: #ccc; -fx-border-radius: 4;");
        Tooltip.install(tile, new Tooltip(tagNames(image)));
        tile.setOnMouseClicked(e -> handleJump(openImages.apply(images, index)));
        return tile;
    }

    private String tagNames(ChronikImage image) {
        if (image.tags().isEmpty()) {
            return "Klicken, um Personen zu markieren";
        }
        StringBuilder sb = new StringBuilder();
        image.tags().forEach(t -> {
            Person p = tree.getPerson(t.personId());
            sb.append(p != null ? p.getFullName() : t.personId()).append('\n');
        });
        return sb.toString().trim();
    }

    private void handleJump(Person person) {
        if (person != null) {
            jumpTarget = person;
            stage.close();
        } else {
            refresh();
        }
    }
}
