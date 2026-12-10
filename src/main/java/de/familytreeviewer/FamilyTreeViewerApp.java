package de.familytreeviewer;

import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.model.Autosave;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.ui.AppIcon;
import de.familytreeviewer.ui.Browser;
import de.familytreeviewer.ui.Dialogs;
import de.familytreeviewer.ui.MainWindow;
import de.familytreeviewer.ui.RecoveryPrompt;
import de.familytreeviewer.ui.StartWindow;
import de.familytreeviewer.ui.Theme;
import javafx.application.Application;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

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
        FileAssociation.ensureRegisteredInBackground();
        // Doppelklick auf eine .chronik im Explorer: Windows übergibt die Datei als Argument
        List<String> args = getParameters().getRaw();
        if (!args.isEmpty()) {
            File file = new File(args.get(0));
            if (file.isFile() && openFile(file, null)) {
                return;
            }
        }
        File lastFile = AppSettings.getLastFile();
        if (AppSettings.isOpenLastFileOnStartup() && lastFile != null && openFile(lastFile, null)) {
            return;
        }
        new StartWindow(stage, this::openFile).show();
    }

    /**
     * Öffnet eine Chronik oder importiert eine GEDCOM-Datei. Gibt es ungespeicherte Änderungen
     * aus einer früheren Sitzung (Absturz), wird vorher gefragt, ob sie wiederhergestellt werden.
     */
    private boolean openFile(File gedFile, Stage owner) {
        ChronikDocument file;
        try {
            Optional<Autosave.Recovery> recovery = ChronikDocument.findRecovery(gedFile.toPath());
            Autosave.Recovery restore = null;
            if (recovery.isPresent()) {
                switch (RecoveryPrompt.ask(owner, gedFile.toPath(), recovery.get())) {
                    case RESTORE -> restore = recovery.get();
                    case DISCARD -> Autosave.discard(recovery.get());
                    case CANCEL -> {
                        return false;
                    }
                }
            }
            file = ChronikDocument.open(gedFile.toPath(), restore);
        } catch (IOException | GedcomParseException e) {
            Dialogs.error(owner, "Datei konnte nicht geöffnet werden", gedFile.getName(), e);
            return false;
        }
        AppSettings.setLastFile(gedFile);
        new MainWindow(new Stage(), file, this::openFile).show();
        return true;
    }
}
