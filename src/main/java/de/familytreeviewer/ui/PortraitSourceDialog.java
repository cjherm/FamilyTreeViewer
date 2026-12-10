package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikImage;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Function;

/**
 * „Porträt wählen“: zeigt alle Bilder der Chronik (zuerst die der Person) zur Auswahl,
 * dazu „Neues Foto von der Festplatte …“ und „Kein Porträt“.
 */
final class PortraitSourceDialog extends Dialog<PortraitSourceDialog.Choice> {

    /** Was gewählt wurde. */
    sealed interface Choice {
    }

    /** Ein vorhandenes Bild der Chronik. */
    record Existing(ChronikImage image) implements Choice {
    }

    /** Ein neues Foto von der Festplatte (wird danach ausgewählt). */
    record FromDisk() implements Choice {
    }

    /** Porträt entfernen. */
    record Remove() implements Choice {
    }

    private static final double THUMB_HEIGHT = 90;

    /**
     * @param ownImages    Bilder, mit denen die Person verknüpft ist
     * @param otherImages  alle übrigen Bilder der Chronik
     * @param currentFile  Bild des aktuellen Porträts (wird hervorgehoben), oder {@code null}
     * @param thumbnails   liefert Vorschaubilder in der angegebenen Höhe
     */
    PortraitSourceDialog(Window owner, String personName, List<ChronikImage> ownImages,
                         List<ChronikImage> otherImages, String currentFile,
                         Function<ChronikImage, Image> thumbnails) {
        initOwner(owner);
        setTitle("Porträt wählen");
        setHeaderText("Porträt für „" + personName + "“ wählen");
        setResizable(true);

        VBox content = new VBox(10);
        content.setPadding(new Insets(12));
        if (ownImages.isEmpty() && otherImages.isEmpty()) {
            content.getChildren().add(Styles.placeholder("Die Chronik enthält noch keine Bilder."));
        }
        if (!ownImages.isEmpty()) {
            content.getChildren().addAll(Styles.bold("Bilder von „" + personName + "“"),
                    tiles(ownImages, currentFile, thumbnails));
        }
        if (!otherImages.isEmpty()) {
            content.getChildren().addAll(Styles.bold("Weitere Bilder der Chronik"),
                    tiles(otherImages, currentFile, thumbnails));
        }
        content.getChildren().add(Styles.hint("Ein Bild anklicken; danach wird der Ausschnitt festgelegt."));

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(360);
        getDialogPane().setContent(scroll);
        getDialogPane().setPrefWidth(620);

        ButtonType fromDisk = Dialogs.button("Neues Foto von der Festplatte …", ButtonBar.ButtonData.LEFT);
        ButtonType remove = Dialogs.button("Kein Porträt", ButtonBar.ButtonData.LEFT);
        getDialogPane().getButtonTypes().add(fromDisk);
        if (currentFile != null) {
            getDialogPane().getButtonTypes().add(remove);
        }
        getDialogPane().getButtonTypes().add(Dialogs.cancelButton());
        setResultConverter(button -> {
            if (button == fromDisk) {
                return new FromDisk();
            }
            return button == remove ? new Remove() : null;
        });
    }

    private Node tiles(List<ChronikImage> images, String currentFile,
                       Function<ChronikImage, Image> thumbnails) {
        FlowPane pane = new FlowPane(8, 8);
        pane.setAlignment(Pos.TOP_LEFT);
        for (ChronikImage image : images) {
            ImageView view = new ImageView(thumbnails.apply(image));
            view.setFitHeight(THUMB_HEIGHT);
            view.setPreserveRatio(true);
            StackPane frame = new StackPane(view);
            frame.setMinHeight(THUMB_HEIGHT);
            Styles.style(frame, "thumbnail-frame");
            if (image.file().equals(currentFile)) {
                Styles.style(frame, "current");
            }
            frame.setCursor(Cursor.HAND);
            Tooltip.install(frame, new Tooltip(image.title() != null ? image.title() : "ohne Titel"));
            frame.setOnMouseClicked(e -> {
                setResult(new Existing(image));
                close();
            });
            pane.getChildren().add(frame);
        }
        return pane;
    }
}
