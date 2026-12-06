package de.familytreeviewer;

import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.ui.ErrorText;
import de.familytreeviewer.ui.MainWindow;
import de.familytreeviewer.ui.StartWindow;
import javafx.application.Application;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;

public class FamilyTreeViewerApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        File lastFile = AppSettings.getLastFile();
        if (AppSettings.isOpenLastFileOnStartup() && lastFile != null && openFile(lastFile, null)) {
            return;
        }
        new StartWindow(stage, this::openFile).show();
    }

    private boolean openFile(File gedFile, Stage owner) {
        ChronikDocument file;
        try {
            file = ChronikDocument.open(gedFile.toPath());
        } catch (IOException | GedcomParseException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            if (owner != null) {
                alert.initOwner(owner);
            }
            alert.setTitle("Datei konnte nicht geöffnet werden");
            alert.setHeaderText(gedFile.getName());
            alert.setContentText(ErrorText.of(e));
            alert.showAndWait();
            return false;
        }
        AppSettings.setLastFile(gedFile);
        new MainWindow(new Stage(), file, this::openFile).show();
        return true;
    }
}
