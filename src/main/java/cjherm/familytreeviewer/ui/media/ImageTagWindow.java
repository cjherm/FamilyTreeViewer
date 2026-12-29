package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.EditDescription.MediaChange;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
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
import javafx.scene.control.Tooltip;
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
 * The buttons above the image turn the image by 90° (only how it is shown, the file stays as it is).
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

    /** Turn symbols (Material Icons "rotate_left" and "rotate_right", Apache License 2.0), 24 × 24. */
    private static final String TURN_LEFT = "M7.11 8.53L5.7 7.11C4.8 8.27 4.24 9.61 4.07 11h2.02c.14-.87.49-1.72 "
            + "1.02-2.47zM6.09 13H4.07c.17 1.39.72 2.73 1.62 3.89l1.41-1.42c-.52-.75-.87-1.59-1.01-2.47z"
            + "m1.01 5.32c1.16.9 2.51 1.44 3.9 1.61V17.9c-.87-.15-1.71-.49-2.46-1.03L7.1 18.32z"
            + "M13 4.07V1L8.45 5.55 13 10V6.09c2.84.48 5 2.94 5 5.91s-2.16 5.43-5 5.91v2.02c3.95-.49 7-3.85 "
            + "7-7.93s-3.05-7.44-7-7.93z";
    private static final String TURN_RIGHT = "M15.55 5.55L11 1v3.07C7.06 4.56 4 7.92 4 12s3.05 7.44 7 7.93v-2.02"
            + "c-2.84-.48-5-2.94-5-5.91s2.16-5.43 5-5.91V10l4.55-4.45zM19.93 11c-.17-1.39-.72-2.73-1.62-3.89"
            + "l-1.42 1.42c.54.75.88 1.6 1.02 2.47h2.02zM13 17.9v2.02c1.39-.17 2.74-.71 3.9-1.61l-1.44-1.44"
            + "c-.75.54-1.59.89-2.46 1.03zm3.89-2.42l1.42 1.41c.9-1.16 1.45-2.5 1.62-3.89h-2.02"
            + "c-.14.87-.48 1.72-1.02 2.48z";

    private final ImageCache cache;
    private final PortraitChooser portraitChooser;

    private final StackPane imageArea = new StackPane();
    private final Pane canvas = new Pane();
    private final ImageView imageView = new ImageView();
    private final Label errorLabel = new Label();
    /** Instead of an image that cannot be shown: why, and a button for the default program. */
    private final VBox unreadable;

    private final Button turnLeft = turnButton(TURN_LEFT, "imageWindow.turnLeft", -1);
    private final Button turnRight = turnButton(TURN_RIGHT, "imageWindow.turnRight", 1);
    /** "One moment please", in the middle while an image loads in the background. */
    private final Label loadingNotice = Styles.label(Texts.get("imageWindow.loading"), "toast");
    /** While a turned image loads, the picture as it was before stays on the screen. */
    private boolean turning;

    private Image image;
    /** Size of the shown image as last known, 0 until it is loaded; lets the user turn on while a turn still loads. */
    private double imageWidth;
    private double imageHeight;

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
        loadingNotice.setMouseTransparent(true);
        imageArea.getChildren().addAll(canvas, unreadable, loadingNotice);
        Styles.style(imageArea, "media-area");
        imageArea.setMinSize(300, 200);
        imageArea.widthProperty().addListener((obs, o, n) -> relayout());
        imageArea.heightProperty().addListener((obs, o, n) -> relayout());

        Button addWithoutPosition = addPersonButton(Texts.get("imageWindow.linkWithoutSpot"),
                Texts.get("imageWindow.linkPerson"), p -> setTag(MediaTag.withoutPosition(p.getId()), null));
        Button removeButton = new Button(Texts.get("imageWindow.removeButton"));
        removeButton.setOnAction(e -> removeCurrent(Texts.get("imageWindow.remove"),
                Texts.get("imageWindow.removeHeader"), Texts.get("imageWindow.removeText"), () -> { }));

        BorderPane center = new BorderPane(imageArea);
        center.setTop(topBar(removeButton, turnLeft, turnRight));
        BorderPane root = new BorderPane(center);
        root.setRight(sidePanel(Texts.get("imageWindow.titlePrompt"), Texts.get("imageWindow.persons"),
                addWithoutPosition, Texts.get("imageWindow.hint")));
        root.setBottom(bottomBar());
        stage.setScene(new Scene(root, 1100, 720));
        stage.setOnHiding(e -> commitTitle());

        loadCurrent();
    }

    private Button turnButton(String symbol, String key, int turns) {
        Button button = new Button();
        button.setGraphic(BookParts.icon(symbol));
        button.setTooltip(new Tooltip(Texts.get(key)));
        button.setAccessibleText(Texts.get(key));
        button.setOnAction(e -> turn(turns));
        return button;
    }

    /** Turns the image by 90° clockwise ({@code 1}) or counterclockwise ({@code -1}). */
    private void turn(int turns) {
        double width = imageWidth;
        double height = imageHeight;
        if (width <= 0 || height <= 0) {
            return; // still loading for the first time
        }
        Log.info("media", "Image turned " + (turns > 0 ? "right" : "left"));
        turning = true;
        turnCurrent(turns, width, height);
        turning = false;
        if (imageWidth <= 0) { // the turned image is still loading
            imageWidth = height;
            imageHeight = width;
        }
    }

    // --- Display ---------------------------------------------------------------

    @Override
    protected void loadCurrent() {
        MediaItem current = current();
        Image loading = cache.fullForViewing(current);
        image = loading;
        // no spots of the image before until this one is there; a turned image replaces the picture at once
        canvas.setVisible(turning && canvas.isVisible());
        canvas.setMouseTransparent(true);
        loadingNotice.setVisible(true);
        unreadable.setVisible(false);
        showTurnButtons(true);
        showFileInfo(FileInfo.text(current, cache.file(current), 0, 0));
        imageWidth = 0;
        imageHeight = 0;
        // only if the user has not paged on in the meantime
        Pictures.onLoaded(loading, () -> {
            if (image == loading) {
                imageWidth = loading.getWidth();
                imageHeight = loading.getHeight();
                imageView.setImage(loading);
                loadingNotice.setVisible(false);
                canvas.setMouseTransparent(false);
                canvas.setVisible(true);
                // an image Windows made smaller does not tell its real size
                boolean real = Math.max(imageWidth, imageHeight) < Pictures.LARGE;
                showFileInfo(FileInfo.text(current, cache.file(current), real ? (int) imageWidth : 0,
                        real ? (int) imageHeight : 0));
                relayout();
            }
        });
        Pictures.onError(loading, () -> {
            if (image == loading) {
                errorLabel.setText(Texts.get(MediaType.isShownByJavaFx(current.file()) ? "imageWindow.damaged"
                        : "imageWindow.noDecoder", GalleryView.fileType(current)));
                unreadable.setVisible(true);
                loadingNotice.setVisible(false);
                canvas.setVisible(false);
                showTurnButtons(false);
            }
        });
        showFrame(Texts.get("imageWindow.position", media.index() + 1, media.size()));
        refresh();
        Platform.runLater(this::relayout);
    }

    private void showTurnButtons(boolean visible) {
        turnLeft.setVisible(visible);
        turnRight.setVisible(visible);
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
            updateApply();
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
