package cjherm.familytreeviewer.app;

import cjherm.familytreeviewer.chronicle.Autosave;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.ChronicleName;
import cjherm.familytreeviewer.chronicle.SampleChronicle;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.log.Logging;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.AppIcon;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Theme;
import cjherm.familytreeviewer.ui.main.BackupFlow;
import cjherm.familytreeviewer.ui.main.ChronicleNameDialog;
import cjherm.familytreeviewer.ui.main.MainWindow;
import cjherm.familytreeviewer.ui.main.RecoveryPrompt;
import cjherm.familytreeviewer.ui.main.StartWindow;
import cjherm.familytreeviewer.ui.update.UpdateFlow;
import cjherm.familytreeviewer.update.Updater;
import cjherm.familytreeviewer.windows.FileAssociation;
import cjherm.familytreeviewer.windows.Restart;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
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
        Theme.apply();
        AppIcon.install();
        Browser.init(getHostServices());
        AppIcon.apply(stage); // before showing, so the taskbar shows it right away
        FileAssociation.ensureRegisteredInBackground(Texts.get("fileAssociation.typeName"),
                Texts.get("fileAssociation.gedcomTypeName"));
        // after an update: report how it went, once the first window is shown
        Platform.runLater(() -> failedUpdate = UpdateFlow.showResult(null));
        // double-click on a .chronik or .ged in Explorer (Windows passes the file as an argument), or a restart
        List<String> args = getParameters().getRaw();
        if (!args.isEmpty()) {
            File file = new File(args.get(0));
            Log.info("app", "Started with a file (double-click in Explorer or restart): " + Log.path(file.toPath()));
            if (file.isFile() && openFile(file, null)) {
                return;
            }
        }
        if (restoreNewChronicle()) {
            return;
        }
        if (AppSettings.isOpenLastFileOnStartup() && openAtStart()) {
            return;
        }
        Log.info("ui", "Start window shown");
        new StartWindow(stage, this::openFile, this::newFile,
                SampleChronicle.original().isPresent() ? this::openSample : null).show();
    }

    /** Opens the bookmarked person, or the last chronicle if there is no bookmark or its file is gone. */
    private boolean openAtStart() {
        AppSettings.Bookmark bookmark = AppSettings.getBookmark();
        if (bookmark != null && bookmark.file().isFile()) {
            Log.info("app", "Opening the bookmark");
            return openFile(bookmark.file(), null, bookmark.personId());
        }
        if (bookmark != null) {
            Log.warn("app", "The bookmarked chronicle no longer exists: " + Log.path(bookmark.file().toPath()));
        }
        File lastFile = AppSettings.getLastFile();
        return lastFile != null && openFile(lastFile, null);
    }

    @Override
    public void stop() {
        Logging.end();
        Restart.launchIfRequested(); // after the log's end, see Restart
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
        return openFile(gedFile, owner, null);
    }

    /** @param personId the bookmarked person to show, or {@code null} for the one last selected */
    private boolean openFile(File gedFile, Stage owner, String personId) {
        ChronicleDocument file;
        long started = System.nanoTime();
        Log.info("file", "Opening " + Log.path(gedFile.toPath()) + " (" + gedFile.length() / 1024 + " KB)");
        try {
            Optional<Autosave.Recovery> recovery = ChronicleDocument.findRecovery(gedFile.toPath());
            Autosave.Recovery restore = null;
            if (recovery.isPresent()) {
                RecoveryPrompt.Choice choice = RecoveryPrompt.ask(owner, gedFile.getName(), recovery.get());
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
            // a damaged chronicle: offer one of its backups, then open it again
            return BackupFlow.offerAfterOpenFailure(owner, gedFile.toPath(), e)
                    && openFile(gedFile, owner, personId);
        }
        AppSettings.setLastFile(gedFile);
        Log.info("file", "Opened " + gedFile.getName() + " (" + file.getFormat() + "): "
                + file.getTree().getPersons().size() + " persons, " + file.getTree().getFamilies().size()
                + " families, " + file.getData().getMediaItems().size() + " media, " + Log.millisSince(started) + " ms");
        new MainWindow(new Stage(), file, this::openFile, this::newFile, this::checkForUpdateOnce).show(personId);
        return true;
    }

    /**
     * A new, empty chronicle: asks for its name, saves it at once in its own folder below
     * {@code Documents\FamilyTreeViewer} and opens it in a new main window; the edit dialog for the first person
     * opens.
     */
    private boolean newFile(Stage owner) {
        Path base = ChronicleNameDialog.baseFolder();
        Optional<String> name = ChronicleNameDialog.ask(owner, true, "", base);
        if (name.isEmpty()) {
            return false;
        }
        Path target = ChronicleName.file(base, name.get());
        ChronicleDocument file;
        try {
            file = ChronicleDocument.createNew();
        } catch (IOException e) {
            Dialogs.error(owner, e, "app.newFailed", "app.newFailedText");
            return false;
        }
        try {
            file.saveAs(target);
        } catch (IOException e) {
            file.close();
            Dialogs.error(owner, e, "save.failed", "save.failedText", target);
            return false;
        }
        AppSettings.setLastFile(target.toFile());
        Log.info("file", "New chronicle created: " + Log.path(target));
        ChronicleNameDialog.showCreated(owner, name.get(), target.getParent());
        new MainWindow(new Stage(), file, this::openFile, this::newFile, this::checkForUpdateOnce).show();
        return true;
    }

    /** Opens the user's copy of the sample chronicle; the copy is made the first time. */
    private boolean openSample(Stage owner) {
        Path base = ChronicleNameDialog.baseFolder();
        Path copy;
        try {
            copy = SampleChronicle.copy(SampleChronicle.original().orElseThrow(), base);
        } catch (IOException | RuntimeException e) {
            Dialogs.error(owner, e, "start.sample", "app.sampleFailed", base);
            return false;
        }
        Log.info("file", "Sample chronicle chosen");
        if (AppSettings.getLastPerson(SampleChronicle.CHRONICLE_ID) == null) {
            AppSettings.setLastPerson(SampleChronicle.CHRONICLE_ID, SampleChronicle.START_PERSON);
        }
        return openFile(copy.toFile(), owner);
    }

    /**
     * A new chronicle that was never saved and has unsaved content from an earlier session (crash): asks whether to
     * restore it (the newest one; others are offered at the next start).
     *
     * @return {@code true} if it was restored and its window is open
     */
    private boolean restoreNewChronicle() {
        try {
            List<Autosave.Recovery> found = ChronicleDocument.findNewRecoveries();
            if (found.isEmpty()) {
                return false;
            }
            Autosave.Recovery recovery = found.get(0);
            RecoveryPrompt.Choice choice = RecoveryPrompt.ask(null, Texts.get("main.untitled"), recovery);
            Log.info("file", "Unsaved new chronicle of an earlier session found; user chose " + choice);
            switch (choice) {
                case RESTORE -> {
                    ChronicleDocument file = ChronicleDocument.restoreNew(recovery);
                    new MainWindow(new Stage(), file, this::openFile, this::newFile, this::checkForUpdateOnce).show();
                    return true;
                }
                case DISCARD -> Autosave.discard(recovery);
                case CANCEL -> {
                    // kept: offered again at the next start
                }
            }
        } catch (IOException | RuntimeException e) {
            Log.warn("file", "Unsaved new chronicle not restored", e);
        }
        return false;
    }
}
