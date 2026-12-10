package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Waagerechte Leiste mit Vorschaubildern aller Bilder, auf denen eine Person markiert
 * bzw. mit denen sie verknüpft ist. Ein Klick öffnet das Bild.
 */
final class ThumbnailStrip extends VBox {

    private static final double THUMB_HEIGHT = 72;

    private final PersonView.ImageSupport images;

    ThumbnailStrip(PersonView.ImageSupport images) {
        super(4);
        this.images = images;
        setPadding(new Insets(6, 12, 2, 12));
        Styles.style(this, "thumbnail-strip");
    }

    /** Zeigt die Bilder der Person; bei {@code null} bleibt die Leiste leer. */
    void show(Person person) {
        getChildren().clear();
        if (person == null) {
            return;
        }
        List<ChronikImage> list = images.imagesOf(person);
        getChildren().add(Styles.bold(list.isEmpty() ? "Bilder" : "Bilder (" + list.size() + ")"));
        if (list.isEmpty()) {
            getChildren().add(Styles.placeholder("Keine Bilder verknüpft. "
                    + "Bilder lassen sich über „Bearbeiten“ hinzufügen."));
            return;
        }
        HBox thumbs = new HBox(8);
        thumbs.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < list.size(); i++) {
            thumbs.getChildren().add(thumbnail(person, list, i));
        }
        ScrollPane scroll = new ScrollPane(thumbs);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPrefViewportHeight(THUMB_HEIGHT + 4);
        scroll.setStyle("-fx-background-color: transparent;");
        getChildren().add(scroll);
    }

    private StackPane thumbnail(Person person, List<ChronikImage> list, int index) {
        ChronikImage image = list.get(index);
        ImageView view = new ImageView(images.thumbnail(image, THUMB_HEIGHT));
        view.setFitHeight(THUMB_HEIGHT);
        view.setPreserveRatio(true);
        StackPane frame = new StackPane(view);
        frame.setMinHeight(THUMB_HEIGHT);
        Styles.style(frame, "thumbnail-frame");
        frame.setCursor(Cursor.HAND);
        Tooltip.install(frame, new Tooltip((image.title() != null ? image.title() : "ohne Titel")
                + "\nKlicken zum Ansehen und Markieren\nRechtsklick: als Porträt verwenden"));
        frame.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                images.open(list, index);
            }
        });
        MenuItem portrait = new MenuItem("Als Porträt verwenden …");
        portrait.setOnAction(e -> images.usePortrait(person, image));
        ContextMenu menu = new ContextMenu(portrait);
        frame.setOnContextMenuRequested(e -> menu.show(frame, e.getScreenX(), e.getScreenY()));
        return frame;
    }
}
