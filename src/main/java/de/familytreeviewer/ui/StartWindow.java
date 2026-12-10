package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.File;
import java.util.function.BiPredicate;

/**
 * Startfenster (Hauptmenü) mit Logo und den Aktionen Fortfahren, Öffnen, Neu und Beenden.
 * Unten lässt sich einstellen, dass beim nächsten Start die letzte Chronik direkt geöffnet und
 * das Hauptmenü übersprungen wird (rückgängig über die Einstellungen).
 */
public class StartWindow {

    private static final double BUTTON_WIDTH = 200;
    private static final double LOGO_SIZE = 120;
    /** Gleicher Text wie in den Einstellungen. */
    static final String AUTO_OPEN_TEXT = "Letzte Chronik automatisch öffnen";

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

        CheckBox autoOpen = new CheckBox(AUTO_OPEN_TEXT);
        autoOpen.setSelected(AppSettings.isOpenLastFileOnStartup());
        autoOpen.setOnAction(e -> AppSettings.setOpenLastFileOnStartup(autoOpen.isSelected()));
        autoOpen.setTooltip(new Tooltip("Beim nächsten Programmstart wird das Hauptmenü übersprungen.\n"
                + "Wieder anzeigen: Chronik → Einstellungen …"));

        VBox root = new VBox(12);
        Image logo = AppIcon.logo();
        if (logo != null) {
            ImageView logoView = new ImageView(logo);
            logoView.setFitWidth(LOGO_SIZE);
            logoView.setFitHeight(LOGO_SIZE);
            logoView.setSmooth(true);
            root.getChildren().add(logoView);
        }
        root.getChildren().addAll(title, continueButton, openButton, newButton, exitButton, autoOpen);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(24, 30, 20, 30));
        VBox.setMargin(title, new Insets(0, 0, 12, 0));
        VBox.setMargin(autoOpen, new Insets(14, 0, 0, 0));

        stage.setTitle("FamilyTreeViewer");
        stage.setScene(new Scene(root, 360, 480));
        stage.setResizable(false);
        stage.show();
    }

    private static Button createButton(String text) {
        Button button = new Button(text);
        button.setPrefWidth(BUTTON_WIDTH);
        return button;
    }

    private void openGedFile() {
        File file = ChronikFileChooser.showOpenDialog(stage);
        if (file != null) {
            open(file);
        }
    }

    private void open(File file) {
        if (onOpenFile.test(file, stage)) {
            stage.close();
        }
    }
}
