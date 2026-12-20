package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;
import javafx.stage.Window;

import java.util.List;
import java.util.Locale;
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

    /** The photo area of a card: the picture fills it (cut to its shape), held by four photo corners. */
    private static final double PHOTO_WIDTH = 172;
    private static final double PHOTO_HEIGHT = 124;
    /** Size of a photo corner and how far it reaches beyond the photo. */
    private static final double CORNER = 20;
    private static final double CORNER_OUTSIDE = 4;
    /** Thumbnails twice as high as shown, so they stay sharp on scaled screens too. */
    private static final double THUMB_HEIGHT = 2 * PHOTO_HEIGHT;
    /** File type box ("JPG", "MP4"), top left on the photo, just beside the photo corner. */
    private static final double BADGE_X = 12;
    private static final double BADGE_Y = 8;
    private final String all = Texts.get("gallery.all");

    private final FamilyTree tree;
    private final ImageCache cache;
    private final MediaOpener mediaOpener;
    private final FlowPane tiles = new FlowPane(22, 22);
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

        Button addButton = new Button(Texts.get("media.add"), BookParts.icon(BookParts.PLUS));
        Styles.style(addButton, "primary-button");
        addButton.setMinWidth(Region.USE_PREF_SIZE);
        addButton.setOnAction(e -> handleJump(addMedia.apply(getScene().getWindow())));

        Label show = new Label(Texts.get("gallery.show"));
        show.setMinWidth(Region.USE_PREF_SIZE);
        Label title = BookParts.pageTitle(Texts.get("page.media"));
        title.setMinWidth(Region.USE_PREF_SIZE);
        HBox header = new HBox(14, title, addButton, show, typeFilter, Styles.style(countLabel, "media-count"));
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(addButton, new Insets(0, 4, 0, 6));
        Styles.style(header, "page-header");

        // room around the cards for the photo corners and the shadow
        tiles.setPadding(new Insets(18, 6, 12, 6));
        ScrollPane scroll = new ScrollPane(tiles);
        scroll.setFitToWidth(true);
        Styles.style(scroll, "media-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Styles.style(this, "gallery");
        setTop(new VBox(header, BookParts.ornament()));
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

    /** A card like a photo in an album: the picture held by four photo corners, title and persons below. */
    private Node tile(List<MediaItem> images, int index) {
        MediaItem image = images.get(index);
        Node picture = image.isImage()
                ? filling(cache.thumbnail(image, THUMB_HEIGHT))
                : MediaTiles.tile(image, PHOTO_WIDTH, PHOTO_HEIGHT, false);
        Pane photo = new Pane(picture,
                corner(-CORNER_OUTSIDE, -CORNER_OUTSIDE, 0, 0, CORNER, 0, 0, CORNER),
                corner(PHOTO_WIDTH - CORNER + CORNER_OUTSIDE, -CORNER_OUTSIDE, 0, 0, CORNER, 0, CORNER, CORNER),
                corner(-CORNER_OUTSIDE, PHOTO_HEIGHT - CORNER + CORNER_OUTSIDE, 0, 0, CORNER, CORNER, 0, CORNER),
                corner(PHOTO_WIDTH - CORNER + CORNER_OUTSIDE, PHOTO_HEIGHT - CORNER + CORNER_OUTSIDE,
                        CORNER, 0, CORNER, CORNER, 0, CORNER));
        if (!fileType(image).isEmpty()) {
            Label type = Styles.label(fileType(image), "media-type-badge");
            type.relocate(BADGE_X, BADGE_Y);
            photo.getChildren().add(type);
        }
        if (image.type() == MediaType.VIDEO) {
            // the symbol until the picture of the video is there; the first child is the picture
            cache.videoFrame(image, PHOTO_WIDTH * 2, frame -> photo.getChildren().set(0, filling(frame)));
        }
        photo.setMinSize(PHOTO_WIDTH, PHOTO_HEIGHT);
        photo.setPrefSize(PHOTO_WIDTH, PHOTO_HEIGHT);
        photo.setMaxSize(PHOTO_WIDTH, PHOTO_HEIGHT);
        Styles.style(photo, "media-photo");

        Label title = Styles.label(MediaTiles.title(image), "media-card-title");
        title.setMaxWidth(PHOTO_WIDTH);
        int count = image.tags().size();
        VBox tile = new VBox(photo, title);
        // without persons no hint: the tooltip says how to tag or link them
        if (count > 0) {
            Label tags = Styles.label(Texts.count("count.persons", count), Styles.SECONDARY_SMALL);
            tags.setMaxWidth(PHOTO_WIDTH);
            tile.getChildren().add(tags);
        }
        VBox.setMargin(title, new Insets(10, 0, 0, 0));
        tile.setCursor(Cursor.HAND);
        Styles.style(tile, "media-card");
        Tooltip.install(tile, new Tooltip(tagNames(image)));
        tile.setOnMouseClicked(e -> handleJump(mediaOpener.open(getScene().getWindow(), images, index)));
        return tile;
    }

    /**
     * The picture filling the photo area: scaled until it covers the area, the overhang cut off evenly on both
     * sides. The thumbnail loads in the background, so the cut is set once its size is known.
     */
    private static Node filling(Image thumbnail) {
        ImageView view = new ImageView(thumbnail);
        view.setFitWidth(PHOTO_WIDTH);
        view.setFitHeight(PHOTO_HEIGHT);
        view.setSmooth(true);
        Runnable cut = () -> {
            double width = thumbnail.getWidth();
            double height = thumbnail.getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            double ratio = PHOTO_WIDTH / PHOTO_HEIGHT;
            double cutWidth = Math.min(width, height * ratio);
            double cutHeight = cutWidth / ratio;
            view.setViewport(new Rectangle2D((width - cutWidth) / 2, (height - cutHeight) / 2, cutWidth, cutHeight));
        };
        if (thumbnail.getProgress() >= 1) {
            cut.run();
        } else {
            thumbnail.progressProperty().addListener((obs, old, progress) -> {
                if (progress.doubleValue() >= 1) {
                    cut.run();
                }
            });
        }
        return view;
    }

    /** File type from the file name in capitals, e.g. "MP4"; empty without an extension. */
    static String fileType(MediaItem item) {
        String name = item.file();
        int dot = name.lastIndexOf('.');
        return dot < 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toUpperCase(Locale.ROOT);
    }

    /** A dark photo corner (triangle) at {@code x, y} with the given three points. */
    private static Node corner(double x, double y, double... points) {
        Polygon corner = new Polygon(points);
        corner.relocate(x, y);
        return Styles.style(corner, "photo-corner");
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
