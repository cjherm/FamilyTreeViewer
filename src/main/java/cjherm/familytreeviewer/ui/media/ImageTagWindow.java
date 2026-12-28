package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.EditDescription.MediaChange;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Pictures;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.person.PersonPicker;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Supplier;

/**
 * Window for viewing an image and tagging persons on it.
 * <ul>
 *   <li>Click into the image: choose a person for this spot.</li>
 *   <li>Drag a tag: move the spot.</li>
 *   <li>Click on a tag: choose another person, use as portrait, remove or jump to the
 *       person.</li>
 * </ul>
 * Every change is an undo step of its own. With several images you can page through them.
 */
class ImageTagWindow extends MediaWindow {

    /** Sets a crop of the image as the person's portrait (with the crop dialog). */
    @FunctionalInterface
    interface PortraitChooser {
        void choose(Window owner, String personId, MediaItem image);
    }

    private static final double MAX_UPSCALE = 3;
    /** Space between the picture and the edge of the stage; its passe-partout (CSS) lies in it. */
    private static final double STAGE_MARGIN = 34;

    private final ImageCache cache;
    private final PortraitChooser portraitChooser;

    private final StackPane imageArea = new StackPane();
    private final Pane canvas = new Pane();
    private final ImageView imageView = new ImageView();
    private final Label errorLabel = new Label();
    /** Instead of an image that cannot be shown: why, and a button for the default program. */
    private final VBox unreadable;

    private Image image;

    /**
     * @param images    the images to page through
     * @param index     the image shown first
     * @param persons   persons for the choice list (sorted)
     * @param onChanged called after every change
     * @param portraitChooser for "Use as portrait …" in a tag's menu
     */
    ImageTagWindow(Window owner, FamilyTree tree, ImageCache cache, List<MediaItem> images, int index,
                   Supplier<List<Person>> persons, Runnable onChanged, PortraitChooser portraitChooser) {
        super(owner, tree, images, index, persons, onChanged);
        this.cache = cache;
        this.portraitChooser = portraitChooser;

        canvas.getChildren().add(imageView);
        canvas.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        imageView.setCursor(Cursor.CROSSHAIR);
        imageView.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                double x = e.getX() / imageView.getFitWidth();
                double y = e.getY() / imageView.getFitHeight();
                PersonPicker.show(imageView, e.getScreenX(), e.getScreenY(), Texts.get("imageWindow.whoIsThis"),
                        persons.get(), p -> setTag(new MediaTag(p.getId(), x, y), null));
            }
        });
        Styles.style(errorLabel, "media-area-text");
        Styles.style(canvas, "media-photo"); // the picture with a passe-partout, like in an album
        errorLabel.setWrapText(true);
        errorLabel.setMaxWidth(460);
        Button external = new Button(Texts.get("player.openExternal"));
        external.setOnAction(e -> cache.openExternally(current()));
        unreadable = new VBox(12, errorLabel, external);
        unreadable.setAlignment(Pos.CENTER);
        imageArea.getChildren().addAll(canvas, unreadable);
        Styles.style(imageArea, "media-area");
        imageArea.setMinSize(300, 200);
        imageArea.widthProperty().addListener((obs, o, n) -> relayout());
        imageArea.heightProperty().addListener((obs, o, n) -> relayout());

        Button addWithoutPosition = addPersonButton(Texts.get("imageWindow.linkWithoutSpot"),
                Texts.get("imageWindow.linkPerson"), p -> setTag(MediaTag.withoutPosition(p.getId()), null));
        Button removeButton = new Button(Texts.get("imageWindow.removeButton"));
        removeButton.setOnAction(e -> removeCurrent(Texts.get("imageWindow.remove"),
                Texts.get("imageWindow.removeHeader"), Texts.get("imageWindow.removeText"), () -> { }));

        BorderPane root = new BorderPane(imageArea);
        root.setRight(sidePanel(Texts.get("imageWindow.titlePrompt"), Texts.get("imageWindow.persons"),
                addWithoutPosition, Texts.get("imageWindow.hint")));
        root.setBottom(bottomBar(removeButton));
        stage.setScene(new Scene(root, 1100, 720));
        stage.setOnHiding(e -> commitTitle());

        loadCurrent();
    }

    // --- Display ---------------------------------------------------------------

    @Override
    protected void loadCurrent() {
        MediaItem current = current();
        Image loading = cache.fullForViewing(current);
        image = loading;
        imageView.setImage(image);
        canvas.setVisible(false); // no spots of the image before until this one is there
        unreadable.setVisible(false);
        // only if the user has not paged on in the meantime
        Pictures.onLoaded(loading, () -> {
            if (image == loading) {
                canvas.setVisible(true);
                relayout();
            }
        });
        Pictures.onError(loading, () -> {
            if (image == loading) {
                errorLabel.setText(Texts.get(MediaType.isShownByJavaFx(current.file()) ? "imageWindow.damaged"
                        : "imageWindow.noDecoder", GalleryView.fileType(current)));
                unreadable.setVisible(true);
            }
        });
        showFrame(Texts.get("imageWindow.position", media.index() + 1, media.size()));
        refresh();
        Platform.runLater(this::relayout);
    }

    @Override
    protected void refresh() {
        showPersons(Texts.get("imageWindow.noneTagged"), Texts.get("imageWindow.removeTag"), this::removeTag,
                tag -> tag.isPositioned() ? null : Texts.get("imageWindow.withoutSpot"));
        relayout();
    }

    @Override
    protected String windowTitle(String title) {
        return Texts.get("imageWindow.title", title);
    }

    /** Scales the image to the available space and redraws the tags. */
    private void relayout() {
        if (image == null || image.isError() || image.getWidth() <= 0) {
            return;
        }
        // room around the picture for its passe-partout and some paper of the stage
        double availableWidth = imageArea.getWidth() - 2 * STAGE_MARGIN;
        double availableHeight = imageArea.getHeight() - 2 * STAGE_MARGIN;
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
        for (MediaTag tag : current().tags()) {
            if (tag.isPositioned()) {
                canvas.getChildren().add(new TagMarker(tag, personName(tag.personId()), w, h,
                        moved -> setTag(moved, tag),
                        e -> tagMenu(tag).show((Node) e.getSource(), e.getScreenX(), e.getScreenY())));
            }
        }
    }

    /** Menu of a tag: choose another person, use as portrait, remove, jump to the person. */
    private ContextMenu tagMenu(MediaTag tag) {
        MenuItem change = new MenuItem(Texts.get("imageWindow.otherPerson"));
        change.setOnAction(e -> {
            var bounds = imageView.localToScreen(tag.x() * imageView.getFitWidth(), tag.y() * imageView.getFitHeight());
            PersonPicker.show(imageView, bounds.getX(), bounds.getY(), Texts.get("imageWindow.whoIsThis"), persons.get(),
                    p -> setTag(new MediaTag(p.getId(), tag.x(), tag.y()), tag));
        });
        MenuItem portrait = new MenuItem(Texts.get("portrait.use"));
        portrait.setDisable(tree.getPerson(tag.personId()) == null);
        portrait.setOnAction(e -> {
            commitTitle();
            portraitChooser.choose(stage, tag.personId(), current());
        });
        MenuItem remove = new MenuItem(Texts.get("imageWindow.removeTag"));
        remove.setOnAction(e -> removeTag(tag));
        MenuItem jump = new MenuItem(Texts.get("imageWindow.jumpTo", personName(tag.personId())));
        jump.setDisable(tree.getPerson(tag.personId()) == null);
        jump.setOnAction(e -> jumpTo(tree.getPerson(tag.personId())));
        return new ContextMenu(change, portrait, remove, jump);
    }

    // --- Changes -------------------------------------------------------------

    /**
     * Sets a tag. {@code replaced} is removed (moving or another person); an existing tag of
     * the same person on this image is replaced.
     */
    private void setTag(MediaTag tag, MediaTag replaced) {
        MediaItem image = current();
        MediaItem updated = replaced == null ? image.withTag(tag) : image.withTagReplaced(replaced, tag);
        MediaChange change;
        if (replaced == null) {
            change = tag.isPositioned() ? MediaChange.TAG : MediaChange.LINK;
        } else if (replaced.personId().equals(tag.personId())) {
            change = MediaChange.MOVE_TAG;
        } else {
            change = MediaChange.CHANGE_TAG;
        }
        apply(personEdit(change, tag.personId()), updated);
    }

    private void removeTag(MediaTag tag) {
        apply(personEdit(MediaChange.REMOVE_TAG, tag.personId()), current().withoutTag(tag));
    }
}
