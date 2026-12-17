package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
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
import javafx.stage.Window;

import java.util.List;
import java.util.stream.Collectors;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Overview of all media of the chronicle (images, audio, video), including those without
 * persons. A filter by type sits on top. A click opens the medium. Right page of the main
 * window (bookmark "Media").
 */
public class GalleryView extends BorderPane {

    /** Opens media; may return a person to jump to. */
    @FunctionalInterface
    interface MediaOpener {
        Person open(Window owner, List<MediaItem> images, int index);
    }

    private static final double THUMB_SIZE = 150;
    private final String all = Texts.get("gallery.all");

    private final FamilyTree tree;
    private final ImageCache cache;
    private final MediaOpener mediaOpener;
    private final FlowPane tiles = new FlowPane(12, 12);
    private final Label countLabel = new Label();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final Consumer<Person> jumpTo;

    /**
     * @param mediaOpener opens images (list, start index) and may return a person to jump to
     * @param addMedia  adds images (owner window) and may return a person to jump to
     * @param jumpTo     shows a person
     */
    GalleryView(FamilyTree tree, ImageCache cache, MediaOpener mediaOpener,
                Function<Window, Person> addMedia, Consumer<Person> jumpTo) {
        this.tree = tree;
        this.cache = cache;
        this.mediaOpener = mediaOpener;
        this.jumpTo = jumpTo;

        typeFilter.getItems().setAll(all, MediaTiles.typeName(MediaType.IMAGE), MediaTiles.typeName(MediaType.AUDIO),
                MediaTiles.typeName(MediaType.VIDEO));
        typeFilter.setValue(all);
        typeFilter.setOnAction(e -> refresh());

        Button addButton = new Button(Texts.get("media.add"));
        addButton.setOnAction(e -> handleJump(addMedia.apply(getScene().getWindow())));

        FlowPane top = new FlowPane(12, 6, addButton, new HBox(8, new Label(Texts.get("gallery.show")), typeFilter), countLabel);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(10));

        tiles.setPadding(new Insets(12));
        ScrollPane scroll = new ScrollPane(tiles);
        scroll.setFitToWidth(true);

        setTop(top);
        setCenter(scroll);
        refresh();
    }

    /** Rebuilds, e.g. after media were added or changed. */
    public void refresh() {
        String filter = typeFilter.getValue();
        List<MediaItem> images = tree.getChronicleData().getMediaItems().stream()
                .filter(i -> all.equals(filter) || MediaTiles.typeName(i.type()).equals(filter))
                .toList();
        countLabel.setText(Texts.count("count.mediaFiles", images.size()));
        tiles.getChildren().clear();
        if (images.isEmpty()) {
            tiles.getChildren().add(Styles.placeholder(all.equals(filter)
                    ? Texts.get("gallery.empty") : Texts.get("gallery.emptyType")));
        }
        for (int i = 0; i < images.size(); i++) {
            tiles.getChildren().add(tile(images, i));
        }
    }

    private Node tile(List<MediaItem> images, int index) {
        MediaItem image = images.get(index);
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

        Label title = new Label(image.title() != null ? image.title() : Texts.get("media.untitled"));
        title.setMaxWidth(THUMB_SIZE);
        int count = image.tags().size();
        Label tags = count == 0
                ? Styles.label(Texts.get(image.isImage() ? "gallery.noneTagged" : "gallery.noneLinked"),
                        Styles.WARNING_SMALL)
                : Styles.label(Texts.count("count.persons", count), Styles.SECONDARY_SMALL);

        VBox tile = new VBox(4, frame, title, tags);
        tile.setPadding(new Insets(6));
        tile.setCursor(Cursor.HAND);
        Styles.style(tile, "gallery-tile");
        Tooltip.install(tile, new Tooltip(tagNames(image)));
        tile.setOnMouseClicked(e -> handleJump(mediaOpener.open(getScene().getWindow(), images, index)));
        return tile;
    }

    private String tagNames(MediaItem image) {
        if (image.tags().isEmpty()) {
            return Texts.get(image.isImage() ? "gallery.clickToTag" : "gallery.clickToLink");
        }
        return image.tags().stream()
                .map(t -> PersonFormat.name(tree, t.personId()))
                .collect(Collectors.joining("\n"));
    }

    private void handleJump(Person person) {
        refresh();
        if (person != null) {
            jumpTo.accept(person);
        }
    }
}
