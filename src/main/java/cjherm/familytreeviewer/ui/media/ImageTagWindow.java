package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.person.PersonPicker;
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
 * Window for viewing an image and tagging persons on it.
 * <ul>
 *   <li>Click into the image: choose a person for this spot.</li>
 *   <li>Drag a tag: move the spot.</li>
 *   <li>Click on a tag: choose another person, use as portrait, remove or jump to the
 *       person.</li>
 * </ul>
 * Every change is an undo step of its own. With several images you can page through them.
 */
public class ImageTagWindow {

    /** Sets a crop of the image as the person's portrait (with the crop dialog). */
    @FunctionalInterface
    interface PortraitChooser {
        void choose(Window owner, String personId, MediaItem image);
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
    private final Button previousButton = new Button(Texts.get("media.previous"));
    private final Button nextButton = new Button(Texts.get("media.next"));

    private Image image;
    private Person jumpTarget;

    /**
     * @param images    the images to page through
     * @param index     the image shown first
     * @param persons   persons for the choice list (sorted)
     * @param onChanged called after every change
     * @param portraitChooser for "Use as portrait …" in a tag's menu
     */
    ImageTagWindow(Window owner, FamilyTree tree, ImageCache cache, List<MediaItem> images, int index,
                   Supplier<List<Person>> persons, Runnable onChanged, PortraitChooser portraitChooser) {
        this.tree = tree;
        this.cache = cache;
        this.persons = persons;
        this.onChanged = onChanged;
        this.portraitChooser = portraitChooser;
        this.files = new ArrayList<>(images.stream().map(MediaItem::file).toList());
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
                PersonPicker.show(imageView, e.getScreenX(), e.getScreenY(), Texts.get("imageWindow.whoIsThis"),
                        persons.get(), p -> setTag(new MediaTag(p.getId(), x, y), null));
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
     * Shows the window and waits until it is closed.
     *
     * @return the person to jump to, or {@code null}
     */
    Person showAndWait() {
        stage.showAndWait();
        return jumpTarget;
    }

    // --- Layout ---------------------------------------------------------------

    private Node sidePanel() {
        titleField.setPromptText(Texts.get("imageWindow.titlePrompt"));
        titleField.setOnAction(e -> commitTitle());
        titleField.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                commitTitle();
            }
        });

        Button addWithoutPosition = new Button(Texts.get("imageWindow.linkWithoutSpot"));
        addWithoutPosition.setOnAction(e -> {
            var bounds = addWithoutPosition.localToScreen(addWithoutPosition.getBoundsInLocal());
            PersonPicker.show(addWithoutPosition, bounds.getMinX(), bounds.getMaxY(), Texts.get("imageWindow.linkPerson"),
                    persons.get(), p -> {
                        if (!current().shows(p.getId())) {
                            setTag(MediaTag.withoutPosition(p.getId()), null);
                        }
                    });
        });

        Label hint = Styles.hint(Texts.get("imageWindow.hint"));


        ScrollPane tagScroll = new ScrollPane(tagList);
        tagScroll.setFitToWidth(true);
        tagScroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(tagScroll, Priority.ALWAYS);

        VBox panel = new VBox(10,
                Styles.bold(Texts.get("media.titleLabel")), titleField,
                new Separator(),
                Styles.bold(Texts.get("imageWindow.persons")), tagScroll, addWithoutPosition,
                new Separator(), hint);
        panel.setPadding(new Insets(12));
        panel.setPrefWidth(290);
        return panel;
    }

    private Node bottomBar() {
        previousButton.setOnAction(e -> show(index - 1));
        nextButton.setOnAction(e -> show(index + 1));

        Button removeButton = new Button(Texts.get("imageWindow.removeButton"));
        removeButton.setOnAction(e -> removeImage());
        Button closeButton = new Button(Texts.get("common.close"));
        closeButton.setCancelButton(true);
        closeButton.setOnAction(e -> stage.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, previousButton, positionLabel, nextButton, spacer, removeButton, closeButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));
        return bar;
    }

    // --- Display ---------------------------------------------------------------

    /** The shown image, or {@code null} if there is none (any more). */
    private MediaItem current() {
        return files.isEmpty() ? null : tree.getChronicleData().getMediaItem(files.get(index));
    }

    private void show(int newIndex) {
        commitTitle();
        index = Math.max(0, Math.min(files.size() - 1, newIndex));
        loadCurrent();
    }

    private void loadCurrent() {
        MediaItem current = current();
        image = cache.full(current);
        imageView.setImage(image);
        errorLabel.setText(image.isError() ? Texts.get("portrait.loadFailed") : "");
        titleField.setText(current.title() == null ? "" : current.title());
        stage.setTitle(Texts.get("imageWindow.title", MediaTiles.title(current)));
        positionLabel.setText(Texts.get("imageWindow.position", index + 1, files.size()));
        previousButton.setDisable(index == 0);
        nextButton.setDisable(index >= files.size() - 1);
        refreshTags();
        Platform.runLater(this::relayout);
    }

    /** Scales the image to the available space and redraws the tags. */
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

    /** List of the tagged persons with a remove button. */
    private void refreshTags() {
        tagList.getChildren().clear();
        List<MediaTag> tags = current().tags();
        if (tags.isEmpty()) {
            tagList.getChildren().add(Styles.placeholder(Texts.get("imageWindow.noneTagged")));
            return;
        }
        for (MediaTag tag : tags) {
            Person person = tree.getPerson(tag.personId());
            Hyperlink link = new Hyperlink(personName(tag.personId()));
            link.setPadding(Insets.EMPTY);
            link.setWrapText(true);
            link.setDisable(person == null);
            link.setTooltip(new Tooltip(Texts.get("media.jumpToPerson")));
            link.setOnAction(e -> jumpTo(person));
            VBox text = new VBox(link);
            if (!tag.isPositioned()) {
                text.getChildren().add(Styles.hint(Texts.get("imageWindow.withoutSpot")));
            }
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip(Texts.get("imageWindow.removeTag")));
            remove.setOnAction(e -> removeTag(tag));
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(6, text, spacer, remove);
            row.setAlignment(Pos.CENTER_LEFT);
            tagList.getChildren().add(row);
        }
    }

    // --- Changes -------------------------------------------------------------

    /**
     * Sets a tag. {@code replaced} is removed (moving or another person); an existing tag of
     * the same person on this image is replaced.
     */
    private void setTag(MediaTag tag, MediaTag replaced) {
        MediaItem image = current();
        MediaItem updated = replaced == null ? image.withTag(tag) : image.withTagReplaced(replaced, tag);
        String name = personName(tag.personId());
        String description;
        if (replaced == null) {
            description = Texts.get(tag.isPositioned() ? "undo.tagOnImage" : "undo.linkWithImage", name);
        } else if (replaced.personId().equals(tag.personId())) {
            description = Texts.get("undo.moveTag", name);
        } else {
            description = Texts.get("undo.changeTag", name);
        }
        apply(description, updated);
    }

    private void removeTag(MediaTag tag) {
        apply(Texts.get("undo.removeTag", personName(tag.personId())), current().withoutTag(tag));
    }

    private void commitTitle() {
        MediaItem image = current();
        if (image == null) {
            return;
        }
        String title = titleField.getText().trim();
        String old = image.title() == null ? "" : image.title();
        if (!title.equals(old)) {
            apply(Texts.get("undo.imageTitle"), image.withTitle(title));
            stage.setTitle(Texts.get("imageWindow.title", title.isEmpty() ? Texts.get("media.untitled") : title));
        }
    }

    private void apply(String description, MediaItem updated) {
        if (tree.editMedia(description, d -> d.replaceMediaItem(updated))) {
            onChanged.run();
        }
        refreshTags();
        relayout();
    }

    private void removeImage() {
        ButtonType removeButton = Dialogs.button(Texts.get("common.remove"), ButtonBar.ButtonData.YES);
        ButtonType result = Dialogs.ask(stage, Alert.AlertType.CONFIRMATION, Texts.get("imageWindow.remove"),
                Texts.get("imageWindow.removeHeader"), Texts.get("imageWindow.removeText"),
                removeButton, Dialogs.cancelButton());
        if (result != removeButton) {
            return;
        }
        String file = files.get(index);
        if (tree.editMedia(Texts.get("imageWindow.remove"), d -> d.removeMediaItem(file))) {
            onChanged.run();
        }
        files.remove(index);
        if (files.isEmpty()) {
            stage.close();
        } else {
            // not show(): the title field still holds the removed one's title, which must not go to the next one
            index = Math.min(index, files.size() - 1);
            loadCurrent();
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
