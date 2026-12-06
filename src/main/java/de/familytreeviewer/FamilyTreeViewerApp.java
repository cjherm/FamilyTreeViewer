package de.familytreeviewer;

import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.model.FamilyTree;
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
        new StartWindow(stage, this::openFile).show();
    }

    private boolean openFile(File gedFile, Stage owner) {
        FamilyTree tree;
        try {
            tree = FamilyTree.load(gedFile.toPath());
        } catch (IOException | GedcomParseException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.initOwner(owner);
            alert.setTitle("Datei konnte nicht geöffnet werden");
            alert.setHeaderText(gedFile.getName());
            alert.setContentText(e.getMessage());
            alert.showAndWait();
            return false;
        }
        AppSettings.setLastFile(gedFile);
        new MainWindow(new Stage(), gedFile, tree, this::openFile).show();
        return true;
    }
}
