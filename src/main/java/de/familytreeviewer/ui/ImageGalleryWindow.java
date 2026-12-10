package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.MediaType;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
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
import java.util.stream.Collectors;
import java.util.function.Function;

/**
 * Übersicht über alle Medien der Chronik (Bilder, Audio, Video) – auch solche ohne Personen.
 * Oben lässt sich nach der Art filtern. Ein Klick öffnet das Medium.
 */
public class ImageGalleryWindow {

    /** Öffnet Medien; liefert ggf. eine Person, zu der gesprungen werden soll. */
    @FunctionalInterface
    interface ImageOpener {
        Person open(Window owner, List<ChronikImage> images, int index);
    }

    private static final double THUMB_SIZE = 150;
    private static final String ALL = "Alle";

    private final Stage stage = new Stage();
    private final FamilyTree tree;
    private final ImageCache cache;
    private final ImageOpener openImages;
    private final FlowPane tiles = new FlowPane(12, 12);
    private final Label countLabel = new Label();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private Person jumpTarget;

    /**
     * @param openImages öffnet Bilder (Liste, Startindex) und liefert ggf. eine Person, zu der
     *                   gesprungen werden soll
     * @param addImages  fügt Bilder hinzu (Besitzerfenster) und liefert ggf. eine Sprung-Person
     */
    ImageGalleryWindow(Window owner, FamilyTree tree, ImageCache cache,
                       ImageOpener openImages, Function<Window, Person> addImages) {
        this.tree = tree;
        this.cache = cache;
        this.openImages = openImages;

        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle("Alle Medien");

        typeFilter.getItems().setAll(ALL, MediaTiles.typeName(MediaType.IMAGE), MediaTiles.typeName(MediaType.AUDIO),
                MediaTiles.typeName(MediaType.VIDEO));
        typeFilter.setValue(ALL);
        typeFilter.setOnAction(e -> refresh());

        Button addButton = new Button("Medien hinzufügen …");
        addButton.setOnAction(e -> handleJump(addImages.apply(stage)));
        Button closeButton = new Button("Schließen");
        closeButton.setCancelButton(true);
        closeButton.setOnAction(e -> stage.close());

        HBox top = new HBox(12, addButton, new Label("Zeigen:"), typeFilter, countLabel);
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
        String filter = typeFilter.getValue();
        List<ChronikImage> images = tree.getChronikData().getImages().stream()
                .filter(i -> ALL.equals(filter) || MediaTiles.typeName(i.type()).equals(filter))
                .toList();
        countLabel.setText(Styles.count(images.size(), "Mediendatei", "Mediendateien"));
        tiles.getChildren().clear();
        if (images.isEmpty()) {
            tiles.getChildren().add(Styles.placeholder(ALL.equals(filter)
                    ? "Noch keine Medien in dieser Chronik." : "Keine Medien dieser Art in der Chronik."));
        }
        for (int i = 0; i < images.size(); i++) {
            tiles.getChildren().add(tile(images, i));
        }
    }

    private Node tile(List<ChronikImage> images, int index) {
        ChronikImage image = images.get(index);
        StackPane frame;
        if (image.isImage()) {
            ImageView view = new ImageView(cache.thumbnail(image, THUMB_SIZE));
            view.setFitWidth(THUMB_SIZE);
            view.setFitHeight(THUMB_SIZE);
            view.setPreserveRatio(true);
            frame = new StackPane(view);
        } else {
            frame = new StackPane(MediaTiles.tile(image, THUMB_SIZE, THUMB_SIZE, false));
        }
        frame.setPrefSize(THUMB_SIZE, THUMB_SIZE);

        Label title = new Label(image.title() != null ? image.title() : "ohne Titel");
        title.setMaxWidth(THUMB_SIZE);
        int count = image.tags().size();
        Label tags = count == 0
                ? Styles.label(image.isImage() ? "keine Person markiert" : "keine Person verknüpft",
                        Styles.WARNING_SMALL)
                : Styles.label(Styles.count(count, "Person", "Personen"), Styles.SECONDARY_SMALL);

        VBox tile = new VBox(4, frame, title, tags);
        tile.setPadding(new Insets(6));
        tile.setCursor(Cursor.HAND);
        Styles.style(tile, "gallery-tile");
        Tooltip.install(tile, new Tooltip(tagNames(image)));
        tile.setOnMouseClicked(e -> handleJump(openImages.open(stage, images, index)));
        return tile;
    }

    private String tagNames(ChronikImage image) {
        if (image.tags().isEmpty()) {
            return image.isImage() ? "Klicken, um Personen zu markieren" : "Klicken, um Personen zu verknüpfen";
        }
        return image.tags().stream()
                .map(t -> PersonFormat.name(tree, t.personId()))
                .collect(Collectors.joining("\n"));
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
