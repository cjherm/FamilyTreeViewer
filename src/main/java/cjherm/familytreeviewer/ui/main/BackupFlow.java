package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.Backups;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ErrorText;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Restoring a {@link Backups backup} of a chronicle: from the menu, or offered when a chronicle can't be opened
 * (user's wish 2026-12-21).
 */
public final class BackupFlow {

    /** Problems where the file itself is fine, so a backup would not help. */
    private static final Set<Problem> FILE_FINE = Set.of(Problem.AUTOSAVE_ALREADY_OPEN, Problem.AUTOSAVE_LOCK_FAILED,
            Problem.AUTOSAVE_RECOVERY_OPEN, Problem.CHRONICLE_NEWER_VERSION);

    private BackupFlow() {
    }

    /**
     * After a chronicle could not be opened: shows the error and, if it has backups and a backup can help, offers
     * to restore one. The file that could not be opened is kept in the backup folder.
     *
     * @return {@code true} if a backup replaced the file (open it again); {@code false} after showing the error
     */
    public static boolean offerAfterOpenFailure(Window owner, Path file, Exception e) {
        List<Backups.Backup> backups = List.of();
        boolean helps = !(e instanceof ProblemException p && FILE_FINE.contains(p.problem()));
        if (helps) {
            try {
                backups = Backups.list(file);
            } catch (IOException listFailed) {
                Log.warn("file", "Backups not listed: " + Log.path(file), listFailed);
            }
        }
        String name = file.getFileName().toString();
        if (backups.isEmpty()) {
            Dialogs.error(owner, e, "app.openFailed", "common.file", name);
            return false;
        }
        Log.error("ui", "Error shown: app.openFailed (backups offered)", e);
        Optional<Backups.Backup> chosen = choose(owner, backups,
                Texts.get("backup.openFailedHeader", name),
                Texts.get("backup.openFailedText", ErrorText.of(e), Backups.FOLDER));
        if (chosen.isEmpty()) {
            Log.info("file", "Backup not restored after the open failure");
            return false;
        }
        return restore(owner, chosen.get(), file, false);
    }

    /**
     * Lets the user choose one of the backups (newest preselected).
     *
     * @return the chosen backup, or empty on "Cancel"
     */
    static Optional<Backups.Backup> choose(Window owner, List<Backups.Backup> backups, String header, String text) {
        DateTimeFormatter time = DateTimeFormatter.ofPattern(Texts.get("common.dateTimeFormat"));
        Label situation = new Label(text);
        situation.setWrapText(true);
        VBox content = new VBox(10, situation);
        content.setMaxWidth(520);
        ToggleGroup group = new ToggleGroup();
        for (int i = 0; i < backups.size(); i++) {
            String when = time.format(backups.get(i).time());
            RadioButton option = new RadioButton(i == 0 ? Texts.get("backup.newest", when) : when);
            option.setToggleGroup(group);
            option.setUserData(backups.get(i));
            option.setSelected(i == 0);
            content.getChildren().add(option);
        }
        ButtonType restore = Dialogs.button(Texts.get("backup.restore"), ButtonBar.ButtonData.OK_DONE);
        ButtonType answer = Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, Texts.get("backup.title"), header,
                content, restore, Dialogs.cancelButton());
        if (answer != restore || group.getSelectedToggle() == null) {
            return Optional.empty();
        }
        return Optional.of((Backups.Backup) group.getSelectedToggle().getUserData());
    }

    /**
     * Replaces the (closed) chronicle file with the backup.
     *
     * @param keepAsBackup the current file can be read: keep it as a backup (otherwise as a damaged file)
     * @return {@code true} if it was restored
     */
    static boolean restore(Window owner, Backups.Backup backup, Path file, boolean keepAsBackup) {
        try {
            Backups.restore(backup, file, keepAsBackup);
            Log.info("file", "Backup restored: " + Log.path(backup.file()));
            return true;
        } catch (IOException | RuntimeException e) {
            Dialogs.error(owner, e, "backup.title", "backup.restoreFailed");
            return false;
        }
    }
}
