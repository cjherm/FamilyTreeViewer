package cjherm.familytreeviewer.ui.update;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ErrorText;
import cjherm.familytreeviewer.ui.common.ProgressDialog;
import cjherm.familytreeviewer.update.Release;
import cjherm.familytreeviewer.update.Updater;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The dialogs around an update: checking (by button or automatically at start), the question
 * with the list of changes, the download with progress and the report after the restart.
 */
public final class UpdateFlow {

    private UpdateFlow() {
    }

    /** Date and time in the format of the current language, e.g. {@code 16.12.2026, 15:32}. */
    static String dateTime(Instant instant) {
        return DateTimeFormatter.ofPattern(Texts.get("common.dateTimeFormat"))
                .format(instant.atZone(ZoneId.systemDefault()));
    }

    /** The running version with its build time, e.g. {@code 1.0.0 from 16.12.2026, 15:32}. */
    public static String currentVersion() {
        Instant built = AppVersion.built();
        return built == null ? AppVersion.version() : Texts.get("settings.versionText", AppVersion.version(), dateTime(built));
    }

    /**
     * Checks for a newer version on request of the user; reports every outcome.
     *
     * @return the downloaded update to install, or {@code null}
     */
    public static Updater.Staged checkByUser(Window owner) {
        String title = Texts.get("update.title");
        Release release;
        try {
            release = ProgressDialog.run(owner, title, Texts.get("update.checking"), progress -> Updater.latest());
        } catch (Exception e) {
            Dialogs.failure(owner, e, "update.title", Texts.get("update.checkFailedHeader"),
                    reason(e) + (offline(e) ? "" : "\n" + Texts.get("update.tryLater")));
            return null;
        }
        if (release == null) {
            Log.info("update", "Manual check cancelled");
            return null;
        }
        Log.info("update", "Manual check: newest release " + release.version() + ", installed " + AppVersion.version());
        if (!Updater.isNewer(release)) {
            Dialogs.ask(owner, Alert.AlertType.INFORMATION, title, Texts.get("update.upToDateHeader"),
                    Texts.get("update.upToDateText", currentVersion()), ButtonType.OK);
            return null;
        }
        return offer(owner, release);
    }

    /**
     * Asks GitHub in the background and offers a newer version. Errors (e.g. no internet) are not
     * reported. The app calls it once per program start if the automatic check is switched on.
     *
     * @param skippedVersion a version whose update just failed (not offered again), or {@code null};
     *                       asked on the UI thread after the check
     * @param install        called with the downloaded update when the user wants to install it
     * @return {@code false} if no check was started (not the built program, or updates not allowed online)
     */
    public static boolean checkAutomatically(Window owner, Supplier<String> skippedVersion,
                                             Consumer<Updater.Staged> install) {
        if (!Updater.isAvailable() || !Http.Feature.UPDATES.allowed()) {
            return false;
        }
        // errors (e.g. no internet) are only logged, no dialog
        Background.run("update-check", "update", "Automatic check failed (tried again at the next start)", () -> {
            Release release = Updater.latest();
            Log.info("update", "Automatic check: newest release " + release.version()
                    + ", installed " + AppVersion.version());
            if (Updater.isNewer(release)) {
                Platform.runLater(() -> {
                    // on the UI thread, after the report of a failed update (showResult) has run
                    if (release.version().equals(skippedVersion.get())) {
                        return;
                    }
                    Updater.Staged staged = offer(owner, release);
                    if (staged != null) {
                        install.accept(staged);
                    }
                });
            }
        });
        return true;
    }

    /** Shows the new version with its changes and downloads it if the user wants. */
    private static Updater.Staged offer(Window owner, Release release) {
        String title = Texts.get("update.title");
        ButtonType install = Dialogs.button(Texts.get("update.install"), ButtonBar.ButtonData.OK_DONE);
        ButtonType later = Dialogs.button(Texts.get("common.later"), ButtonBar.ButtonData.CANCEL_CLOSE);
        String published = release.published() == null ? "–" : dateTime(release.published());
        Label text = new Label(Texts.get("update.availableText", published, currentVersion()));
        text.setWrapText(true);
        text.setMaxWidth(460);
        VBox content = new VBox(10, text);
        if (!release.notes().isBlank()) {
            Button showNotes = new Button(Texts.get("update.showNotes"));
            showNotes.setOnAction(e -> showNotes(showNotes.getScene().getWindow(), release));
            content.getChildren().add(showNotes);
        }
        if (Dialogs.ask(owner, Alert.AlertType.INFORMATION, title,
                Texts.get("update.availableHeader", release.version()), content, install, later) != install) {
            Log.info("update", "Offer of " + release.version() + ": later");
            return null;
        }
        Log.info("update", "Downloading " + release.version() + " (" + release.size() / (1024 * 1024) + " MB)");
        long started = System.nanoTime();
        try {
            Updater.Staged staged = ProgressDialog.run(owner, title, Texts.get("update.downloading", release.version()),
                    progress -> Updater.download(release, progress));
            Log.info("update", staged == null ? "Download cancelled"
                    : "Downloaded and checked in " + Log.millisSince(started) / 1000 + " s");
            return staged;
        } catch (Exception e) {
            Dialogs.failure(owner, e, "update.title", Texts.get("update.downloadFailedHeader"),
                    reason(e) + "\n\n" + Texts.get("update.oldVersionStays"));
            return null;
        }
    }

    /** The changes of the new version (the release notes) in a window of their own. */
    private static void showNotes(Window owner, Release release) {
        TextArea notes = new TextArea(release.notes());
        notes.setEditable(false);
        notes.setWrapText(true);
        notes.setPrefRowCount(14);
        notes.setPrefColumnCount(60);
        Dialogs.ask(owner, Alert.AlertType.NONE, Texts.get("update.title"),
                Texts.get("update.notesHeader", release.version()), notes, Dialogs.closeButton());
    }

    /**
     * Why talking to the update server failed: the known problems have their own text, anything else (no internet,
     * connection lost) means the server cannot be reached.
     */
    private static String reason(Exception e) {
        return ErrorText.isUnexpected(e) ? Texts.get("update.unreachable") : ErrorText.of(e);
    }

    /** Online functions are switched off in the settings: checking the internet connection would not help. */
    private static boolean offline(Exception e) {
        return e instanceof ProblemException p && p.problem() == Problem.ONLINE_NOT_ALLOWED;
    }

    /**
     * Reports the outcome of the update that ran before this start (if there was one).
     *
     * @return the version whose update failed, or {@code null}
     */
    public static String showResult(Window owner) {
        Optional<Updater.Result> taken = Updater.takeResult();
        taken.ifPresent(result -> {
            Log.info("update", "Result of the update to " + result.version() + ": "
                    + (result.ok() ? "ok" : "failed, " + result.message()));
            if (result.ok()) {
                Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("update.title"),
                        Texts.get("update.doneHeader", result.version()), (String) null, ButtonType.OK);
            } else {
                Dialogs.ask(owner, Alert.AlertType.ERROR, Texts.get("update.title"),
                        Texts.get("update.failedHeader", result.version()),
                        Texts.get("update.failedText", problem(result.message()), currentVersion()), ButtonType.OK);
            }
        });
        return taken.filter(result -> !result.ok()).map(Updater.Result::version).orElse(null);
    }

    /** The update script reports known problems as {@code code:<name>}, other errors as system messages. */
    private static String problem(String message) {
        return switch (message) {
            case "code:start-failed" -> Texts.get("update.problemStartFailed");
            case "code:still-running" -> Texts.get("update.problemStillRunning");
            case "code:no-admin" -> Texts.get("update.problemNoAdmin");
            default -> message;
        };
    }
}
