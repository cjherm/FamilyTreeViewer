package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.util.List;

/**
 * Eigenes Fenster für die Personenliste. Gehört zum Hauptfenster (wird mit ihm minimiert und
 * geschlossen) und steht beim ersten Öffnen direkt links daneben. Position, Größe und ob es
 * offen ist, werden gespeichert.
 */
final class PersonListWindow {

    private static final double DEFAULT_WIDTH = 300;

    private final Stage stage = new Stage();
    private final Stage owner;
    private boolean placed;

    PersonListWindow(Stage owner, PersonListPane list) {
        this.owner = owner;
        stage.initOwner(owner);
        stage.setTitle("Personen");
        stage.setScene(new Scene(list, DEFAULT_WIDTH, 600));
        stage.setMinWidth(200);
        stage.setMinHeight(250);
        // Nur das Schließen per X merkt sich „geschlossen“; mit dem Hauptfenster schließt es auch,
        // soll beim nächsten Mal aber wieder erscheinen.
        stage.setOnCloseRequest(e -> AppSettings.setPersonListVisible(false));
        stage.setOnHiding(e -> AppSettings.setPersonListBounds(
                stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()));
    }

    /**
     * Übernimmt die Tastenkürzel des Hauptfensters (Speichern, Rückgängig, …), damit sie auch
     * gelten, während die Liste den Fokus hat. Erst aufrufen, wenn das Hauptmenü angezeigt wird.
     */
    void shareAccelerators(Scene mainScene) {
        stage.getScene().getAccelerators().putAll(mainScene.getAccelerators());
    }

    void show() {
        if (!placed) {
            place();
            placed = true;
        }
        stage.show();
    }

    void hide() {
        stage.hide();
    }

    ReadOnlyBooleanProperty showingProperty() {
        return stage.showingProperty();
    }

    /** Gespeicherte Position, sonst links neben dem Hauptfenster. */
    private void place() {
        double[] saved = AppSettings.getPersonListBounds();
        if (saved != null && !Screen.getScreensForRectangle(saved[0], saved[1], saved[2], saved[3]).isEmpty()) {
            stage.setX(saved[0]);
            stage.setY(saved[1]);
            stage.setWidth(saved[2]);
            stage.setHeight(saved[3]);
            return;
        }
        List<Screen> screens = Screen.getScreensForRectangle(owner.getX(), owner.getY(),
                owner.getWidth(), owner.getHeight());
        Rectangle2D area = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
        double width = DEFAULT_WIDTH;
        double x = owner.getX() - width;
        if (x < area.getMinX()) {
            // Kein Platz links: Hauptfenster nach rechts schieben, soweit es auf den Bildschirm passt
            double shift = Math.min(area.getMinX() - x,
                    Math.max(0, area.getMaxX() - (owner.getX() + owner.getWidth())));
            owner.setX(owner.getX() + shift);
            x = Math.max(area.getMinX(), owner.getX() - width);
        }
        stage.setX(x);
        stage.setY(owner.getY());
        stage.setWidth(width);
        stage.setHeight(Math.min(owner.getHeight(), area.getHeight()));
    }
}
