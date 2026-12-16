package cjherm.familytreeviewer;

import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.model.Autosave;
import cjherm.familytreeviewer.model.ChronikDocument;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.AppIcon;
import cjherm.familytreeviewer.ui.Browser;
import cjherm.familytreeviewer.ui.Dialogs;
import cjherm.familytreeviewer.ui.MainWindow;
import cjherm.familytreeviewer.ui.RecoveryPrompt;
import cjherm.familytreeviewer.ui.StartWindow;
import cjherm.familytreeviewer.ui.Theme;
import cjherm.familytreeviewer.ui.UpdateFlow;
import javafx.application.Application;
import javafx.application.Platform;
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
        AppIcon.apply(stage); // before showing, so the taskbar shows it right away
        FileAssociation.ensureRegisteredInBackground();
        // after an update: report how it went, once the first window is shown
        Platform.runLater(() -> UpdateFlow.showResult(null));
        // double-click on a .chronik in Explorer: Windows passes the file as an argument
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
     * Opens a chronik or imports a GEDCOM file. If there are unsaved changes from an earlier
     * session (crash), the user is asked first whether to restore them.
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
            Dialogs.error(owner, Texts.get("app.openFailed"), gedFile.getName(), e);
            return false;
        }
        AppSettings.setLastFile(gedFile);
        new MainWindow(new Stage(), file, this::openFile).show();
        return true;
    }
}
