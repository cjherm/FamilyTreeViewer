package cjherm.familytreeviewer.app;

import cjherm.familytreeviewer.chronicle.Autosave;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.log.Logging;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.AppIcon;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Theme;
import cjherm.familytreeviewer.ui.main.MainWindow;
import cjherm.familytreeviewer.ui.main.RecoveryPrompt;
import cjherm.familytreeviewer.ui.main.StartWindow;
import cjherm.familytreeviewer.ui.update.UpdateFlow;
import cjherm.familytreeviewer.update.Updater;
import cjherm.familytreeviewer.windows.FileAssociation;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The JavaFX application: shows the start window or opens a chronicle directly (a file passed by a double-click
 * in Explorer, or the last one if the setting says so), asks about crash recovery and creates a {@link MainWindow}
 * per opened chronicle. Owns what lasts for the whole program start, e.g. the automatic update check.
 */
public class FamilyTreeViewerApp extends Application {

    /** Whether the automatic update check ran in this program start (it runs at most once). */
    private boolean updateChecked;
    /** A version whose update failed before this start: not offered automatically again. */
    private String failedUpdate;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Logging.watchUserInterface(Platform::runLater);
        logScreens();
        Theme.apply(Theme.named(AppSettings.getTheme()));
        AppIcon.install();
        Browser.init(getHostServices());
        AppIcon.apply(stage); // before showing, so the taskbar shows it right away
        FileAssociation.ensureRegisteredInBackground(Texts.get("fileAssociation.typeName"));
        // after an update: report how it went, once the first window is shown
        Platform.runLater(() -> failedUpdate = UpdateFlow.showResult(null));
        // double-click on a .chronik in Explorer: Windows passes the file as an argument
        List<String> args = getParameters().getRaw();
        if (!args.isEmpty()) {
            File file = new File(args.get(0));
            Log.info("app", "Started with a file (double-click in Explorer): " + Log.path(file.toPath()));
            if (file.isFile() && openFile(file, null)) {
                return;
            }
        }
        File lastFile = AppSettings.getLastFile();
        if (AppSettings.isOpenLastFileOnStartup() && lastFile != null && openFile(lastFile, null)) {
            return;
        }
        Log.info("ui", "Start window shown");
        new StartWindow(stage, this::openFile).show();
    }

    @Override
    public void stop() {
        Logging.end();
    }

    /** Screens and their scaling, for layout problems. */
    private static void logScreens() {
        StringBuilder screens = new StringBuilder();
        for (javafx.stage.Screen screen : javafx.stage.Screen.getScreens()) {
            javafx.geometry.Rectangle2D b = screen.getBounds();
            screens.append(screens.isEmpty() ? "" : "; ")
                    .append((int) b.getWidth()).append('x').append((int) b.getHeight())
                    .append(" at ").append((int) b.getMinX()).append(',').append((int) b.getMinY())
                    .append(", scale ").append(screen.getOutputScaleX())
                    .append(screen == javafx.stage.Screen.getPrimary() ? " (primary)" : "");
        }
        Log.info("app", "JavaFX " + System.getProperty("javafx.runtime.version") + ", screens: " + screens);
    }

    /**
     * Opens a chronicle or imports a GEDCOM file. If there are unsaved changes from an earlier
     * session (crash), the user is asked first whether to restore them.
     */
    /**
     * The automatic update check, once per program start and only if switched on in the settings; called by
     * every main window when it is shown (opening another chronicle creates a new one).
     */
    private void checkForUpdateOnce(Window owner, Consumer<Updater.Staged> install) {
        if (!updateChecked && AppSettings.isAutoUpdateCheck()) {
            updateChecked = UpdateFlow.checkAutomatically(owner, () -> failedUpdate, install);
        }
    }

    private boolean openFile(File gedFile, Stage owner) {
        ChronicleDocument file;
        long started = System.nanoTime();
        Log.info("file", "Opening " + Log.path(gedFile.toPath()) + " (" + gedFile.length() / 1024 + " KB)");
        try {
            Optional<Autosave.Recovery> recovery = ChronicleDocument.findRecovery(gedFile.toPath());
            Autosave.Recovery restore = null;
            if (recovery.isPresent()) {
                RecoveryPrompt.Choice choice = RecoveryPrompt.ask(owner, gedFile.toPath(), recovery.get());
                Log.info("file", "Unsaved changes of an earlier session found; user chose " + choice);
                switch (choice) {
                    case RESTORE -> restore = recovery.get();
                    case DISCARD -> Autosave.discard(recovery.get());
                    case CANCEL -> {
                        return false;
                    }
                }
            }
            file = ChronicleDocument.open(gedFile.toPath(), restore);
        } catch (IOException | GedcomParseException e) {
            Dialogs.error(owner, e, "app.openFailed", "common.file", gedFile.getName());
            return false;
        }
        AppSettings.setLastFile(gedFile);
        Log.info("file", "Opened " + gedFile.getName() + " (" + file.getFormat() + "): "
                + file.getTree().getPersons().size() + " persons, " + file.getTree().getFamilies().size()
                + " families, " + file.getData().getMediaItems().size() + " media, " + Log.millisSince(started) + " ms");
        new MainWindow(new Stage(), file, this::openFile, this::checkForUpdateOnce).show();
        return true;
    }
}
