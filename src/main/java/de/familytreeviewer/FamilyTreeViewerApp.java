package de.familytreeviewer;

import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.ui.AppIcon;
import de.familytreeviewer.ui.Browser;
import de.familytreeviewer.ui.Dialogs;
import de.familytreeviewer.ui.MainWindow;
import de.familytreeviewer.ui.StartWindow;
import de.familytreeviewer.ui.Theme;
import javafx.application.Application;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;

public class FamilyTreeViewerApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Theme.apply(AppSettings.getTheme());
        AppIcon.install();
        Browser.init(getHostServices());
        AppIcon.apply(stage); // schon vor dem Anzeigen, damit die Taskleiste es sofort zeigt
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
            Dialogs.error(owner, "Datei konnte nicht geöffnet werden", gedFile.getName(), e);
            return false;
        }
        AppSettings.setLastFile(gedFile);
        new MainWindow(new Stage(), file, this::openFile).show();
        return true;
    }
}
