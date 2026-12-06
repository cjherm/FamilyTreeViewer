package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.function.BiPredicate;

/**
 * Startfenster mit den Aktionen Fortfahren, Öffnen, Neu und Beenden.
 */
public class StartWindow {

    private static final double BUTTON_WIDTH = 200;

    private final Stage stage;
    private final BiPredicate<File, Stage> onOpenFile;

    /**
     * @param stage      das Fenster, in dem der Startbildschirm angezeigt wird
     * @param onOpenFile öffnet die gewählte .ged-Datei (zweites Argument: dieses Fenster
     *                   als Besitzer für Fehlermeldungen); liefert {@code true} bei Erfolg,
     *                   dann schließt sich das Startfenster
     */
    public StartWindow(Stage stage, BiPredicate<File, Stage> onOpenFile) {
        this.stage = stage;
        this.onOpenFile = onOpenFile;
    }

    public void show() {
        Label title = new Label("FamilyTreeViewer");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");

        Button continueButton = createButton("Fortfahren");
        File lastFile = AppSettings.getLastFile();
        if (lastFile != null) {
            continueButton.setTooltip(new Tooltip(lastFile.getAbsolutePath()));
            continueButton.setOnAction(e -> open(lastFile));
        } else {
            continueButton.setDisable(true);
        }

        Button openButton = createButton("Öffnen");
        openButton.setOnAction(e -> openGedFile());

        Button newButton = createButton("Neu");
        newButton.setDisable(true); // noch nicht implementiert

        Button exitButton = createButton("Beenden");
        exitButton.setOnAction(e -> Platform.exit());

        VBox root = new VBox(12, title, continueButton, openButton, newButton, exitButton);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30));
        VBox.setMargin(title, new Insets(0, 0, 12, 0));

        stage.setTitle("FamilyTreeViewer");
        stage.setScene(new Scene(root, 360, 320));
        stage.setResizable(false);
        stage.show();
    }

    private static Button createButton(String text) {
        Button button = new Button(text);
        button.setPrefWidth(BUTTON_WIDTH);
        return button;
    }

    private void openGedFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("GEDCOM-Datei öffnen");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("GEDCOM-Dateien (*.ged)", "*.ged", "*.GED"),
                new FileChooser.ExtensionFilter("Alle Dateien", "*.*"));
        chooser.setInitialDirectory(AppSettings.getLastDirectory());

        File file = chooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        AppSettings.setLastDirectory(file.getParentFile());
        open(file);
    }

    private void open(File file) {
        if (onOpenFile.test(file, stage)) {
            stage.close();
        }
    }
}
