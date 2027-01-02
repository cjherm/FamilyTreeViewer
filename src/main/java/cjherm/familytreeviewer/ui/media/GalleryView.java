package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Pictures;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.MediaFormat;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.person.PersonSearchField;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Overview of all media of the chronicle (images, audio, video), including those without
 * persons. A search field and a filter by type sit on top. A click opens the medium. Right page of the main
 * window (bookmark "Media").
 */
public class GalleryView extends BorderPane {

    /** Opens media; may return a person to jump to. */
    @FunctionalInterface
    interface MediaOpener {
        Person open(Window owner, List<MediaItem> images, int index);
    }

    /** Media whose file cannot be found, and how to find them again. */
    interface Missing {
        /** Keys of the media not found at the last check. */
        Set<String> keys();

        /** Checks again in the background; {@code changed} on the FX thread if the result changed. */
        void check(Runnable changed);

        /** The user looks for the file of one medium. */
        void find(Window owner, MediaItem item);

        /** The user chooses a folder to search for all missing files. */
        void searchFolder(Window owner);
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
    /** Warning symbol of a missing file, top right on the photo, just beside the photo corner. */
    private static final double WARNING_SIZE = 24;
    private static final double TOOLTIP_WIDTH = 380;
    private final String all = Texts.get("gallery.all");

    private final FamilyTree tree;
    private final ImageCache cache;
    private final MediaOpener mediaOpener;
    private final FlowPane tiles = new FlowPane(22, 22);
    private final Label countLabel = new Label();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final TextField searchField = new TextField();
    /** The cards are rebuilt when typing pauses, not at every letter. */
    private final PauseTransition typing = new PauseTransition(Duration.millis(200));
    private final Consumer<Person> jumpTo;
    private final Missing missing;
    private final Label missingText = new Label();
    private final HBox missingBar;

    /**
     * @param mediaOpener opens images (list, start index) and may return a person to jump to
     * @param addMedia  adds images (owner window) and may return a person to jump to
     * @param jumpTo     shows a person
     * @param missing    media whose file is missing
     */
    GalleryView(FamilyTree tree, ImageCache cache, MediaOpener mediaOpener,
                Function<Window, Person> addMedia, Consumer<Person> jumpTo, Missing missing) {
        this.tree = tree;
        this.cache = cache;
        this.mediaOpener = mediaOpener;
        this.jumpTo = jumpTo;
        this.missing = missing;

        // "3 files could not be found" with a search in a folder, only while files are missing
        Label symbol = Styles.label("!", "media-missing-symbol");
        missingText.setWrapText(true);
        Button searchFolder = new Button(Texts.get("missingMedia.searchFolder"));
        searchFolder.setMinWidth(Region.USE_PREF_SIZE);
        searchFolder.setOnAction(e -> missing.searchFolder(getScene().getWindow()));
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        missingBar = new HBox(10, symbol, missingText, gap, searchFolder);
        missingBar.setAlignment(Pos.CENTER_LEFT);
        Styles.style(missingBar, "media-missing-bar");
        Help.on(missingBar, "media-missing");
        missingBar.managedProperty().bind(missingBar.visibleProperty());
        missingBar.setVisible(false);

        typeFilter.getItems().setAll(all, MediaTiles.typeName(MediaType.IMAGE), MediaTiles.typeName(MediaType.AUDIO),
                MediaTiles.typeName(MediaType.VIDEO));
        typeFilter.setValue(all);
        typeFilter.setOnAction(e -> refresh());

        searchField.setPromptText(Texts.get("gallery.searchPrompt"));
        Styles.style(searchField, "register-search");
        typing.setOnFinished(e -> render());
        searchField.textProperty().addListener((obs, old, text) -> typing.playFromStart());
        searchField.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE && !searchField.getText().isEmpty()) {
                searchField.clear();
                e.consume();
            }
        });
        Node search = Help.on(PersonSearchField.withSearchIcon(searchField), "media-search");

        Button addButton = new Button(Texts.get("media.add"), BookParts.icon(BookParts.PLUS));
        Styles.style(addButton, "primary-button");
        addButton.setMinWidth(Region.USE_PREF_SIZE);
        Help.on(addButton, "media-add");
        addButton.setOnAction(e -> {
            int before = tree.getChronicleData().getMediaItems().size();
            Person person = addMedia.apply(getScene().getWindow());
            if (tree.getChronicleData().getMediaItems().size() > before) {
                searchField.clear(); // so the new media are to be seen
            }
            handleJump(person);
        });

        Label show = new Label(Texts.get("gallery.show"));
        show.setMinWidth(Region.USE_PREF_SIZE);
        Label title = BookParts.pageTitle(Texts.get("page.media"));
        title.setMinWidth(Region.USE_PREF_SIZE);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox header = new HBox(14, title, addButton, space, search);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setMargin(addButton, new Insets(0, 4, 0, 6));
        HBox filters = new HBox(14, show, typeFilter, Styles.style(countLabel, "media-count"));
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.setPadding(new Insets(10, 0, 0, 0));
        Styles.style(header, "page-header");

        // room around the cards for the photo corners and the shadow
        tiles.setPadding(new Insets(18, 6, 12, 6));
        ScrollPane scroll = new ScrollPane(tiles);
        scroll.setFitToWidth(true);
        Styles.style(scroll, "media-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Styles.style(this, "gallery");
        Help.on(this, "media-page");
        setTop(new VBox(header, BookParts.ornament(), filters, missingBar));
        setCenter(scroll);
        refresh();
    }

    /** Rebuilds, e.g. after media were added or changed, and checks again which files are missing. */
    public void refresh() {
        render();
        missing.check(this::render);
    }

    private void render() {
        Set<String> missingKeys = missing.keys();
        long missingCount = tree.getChronicleData().getMediaItems().stream()
                .filter(i -> missingKeys.contains(i.file())).count();
        missingText.setText(Texts.count("missingMedia.notFound", missingCount));
        missingBar.setVisible(missingCount > 0);
        String filter = typeFilter.getValue();
        MediaFilter wanted = new MediaFilter(tree, searchField.getText());
        List<MediaItem> images = tree.getChronicleData().getMediaItems().stream()
                .filter(i -> all.equals(filter) || MediaTiles.typeName(i.type()).equals(filter))
                .filter(wanted::matches)
                .toList();
        countLabel.setText(Texts.count("count.mediaFiles", images.size()));
        tiles.getChildren().clear();
        if (images.isEmpty()) {
            tiles.getChildren().add(Styles.placeholder(!wanted.isEmpty()
                    ? Texts.get("gallery.nothingFound") : all.equals(filter)
                    ? Texts.get("gallery.empty") : Texts.get("gallery.emptyType")));
        }
        for (int i = 0; i < images.size(); i++) {
            tiles.getChildren().add(tile(images, i));
        }
    }

    /** A card like a photo in an album: the picture held by four photo corners, title and persons below. */
    private Node tile(List<MediaItem> images, int index) {
        MediaItem image = images.get(index);
        boolean lost = missing.keys().contains(image.file());
        Node picture = image.isImage() && !lost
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
        if (lost) {
            Label warning = Styles.label("!", "media-missing-badge");
            warning.setMinSize(WARNING_SIZE, WARNING_SIZE);
            warning.setPrefSize(WARNING_SIZE, WARNING_SIZE);
            warning.setAlignment(Pos.CENTER);
            warning.relocate(PHOTO_WIDTH - WARNING_SIZE - BADGE_X, BADGE_Y);
            warning.setCursor(Cursor.HAND);
            Tooltip.install(warning, new Tooltip(Texts.get("missingMedia.badgeTooltip")));
            warning.setOnMouseClicked(e -> {
                e.consume();
                missing.find(getScene().getWindow(), image);
            });
            photo.getChildren().add(Help.on(warning, "media-missing"));
        } else if (image.isImage()) {
            // e.g. Windows has no decoder for the format: the symbol instead of an empty card; the first child is the picture
            Pictures.onError(cache.thumbnail(image, THUMB_HEIGHT), () -> photo.getChildren()
                    .set(0, MediaTiles.tile(image, PHOTO_WIDTH, PHOTO_HEIGHT, false)));
        } else if (image.type() == MediaType.VIDEO) {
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
        String dateAndPlace = MediaFormat.dateAndPlace(image);
        if (dateAndPlace != null) {
            Label when = Styles.label(dateAndPlace, Styles.SECONDARY_SMALL);
            when.setMaxWidth(PHOTO_WIDTH);
            tile.getChildren().add(when);
        }
        // without persons no hint: the tooltip says how to tag or link them
        if (count > 0) {
            Label tags = Styles.label(Texts.count("count.persons", count), Styles.SECONDARY_SMALL);
            tags.setMaxWidth(PHOTO_WIDTH);
            tile.getChildren().add(tags);
        }
        VBox.setMargin(title, new Insets(10, 0, 0, 0));
        tile.setCursor(Cursor.HAND);
        Styles.style(tile, "media-card");
        Help.on(tile, "media-card");
        String details = MediaFormat.shortDetails(image);
        Tooltip tooltip = new Tooltip(lost ? Texts.get("missingMedia.badgeTooltip")
                : details == null ? tagNames(image) : details + "\n\n" + tagNames(image));
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(TOOLTIP_WIDTH);
        Tooltip.install(tile, tooltip);
        // a missing file cannot be shown: a click looks for it instead
        tile.setOnMouseClicked(e -> {
            if (lost) {
                missing.find(getScene().getWindow(), image);
            } else {
                handleJump(mediaOpener.open(getScene().getWindow(), images, index));
            }
        });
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
