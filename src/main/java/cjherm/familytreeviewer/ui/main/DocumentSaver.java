package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.ChronicleName;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Saving an open file with all prompts: overwriting on the first save and unsaved changes.
 * It always saves as a chronicle; an imported GEDCOM file becomes a chronicle on the first save
 * (GEDCOM is only created by export). A chronicle gets a new file only under a name the user enters, in its own
 * folder below {@code Documents\FamilyTreeViewer} (see {@link ChronicleName}).
 */
final class DocumentSaver {

    private final Window owner;
    private final ChronicleDocument file;
    private final Runnable onSaved;
    /** Whether overwriting the file was already confirmed in this session. */
    private boolean overwriteConfirmed;

    /** @param onSaved called after a successful save */
    DocumentSaver(Window owner, ChronicleDocument file, Runnable onSaved) {
        this.owner = owner;
        this.file = file;
        this.onSaved = onSaved;
        // created or saved under a new name just now: it is the user's own new file, no need to ask
        this.overwriteConfirmed = file.isWrittenInThisSession();
    }

    /** Saves to the open chronicle. @return {@code true} if it was saved */
    boolean save() {
        Step step = firstStep(file.isImported() || file.isNew(), overwriteConfirmed);
        if (step == Step.SAVE_AS) {
            return saveAs();
        }
        if (step == Step.ASK_OVERWRITE) {
            Boolean overwrite = askOverwrite();
            if (overwrite == null) {
                return false;
            }
            if (!overwrite) {
                return saveAs();
            }
        }
        long started = System.nanoTime();
        try {
            file.save();
            logSaved("Saved", file.getFile(), started);
        } catch (IOException e) {
            Dialogs.error(owner, e, "save.failed", "save.failedText", file.getFile());
            return false;
        }
        overwriteConfirmed = true;
        onSaved.run();
        return true;
    }

    private void logSaved(String what, Path target, long started) {
        long millis = Log.millisSince(started);
        String text = what + " " + Log.path(target) + " (" + target.toFile().length() / 1024 + " KB) in " + millis + " ms";
        if (millis > 5_000) {
            Log.warn("file", "Slow: " + text);
        } else {
            Log.info("file", text);
        }
    }

    /**
     * Saves under a new name, which is the open chronicle from then on: asks for the name, and for a chronicle
     * that already has a file whether to move it there or to make a copy (user's decision 2026-12-21).
     */
    boolean saveAs() {
        Path base = ChronicleNameDialog.baseFolder();
        boolean hasFile = !file.isImported() && !file.isNew();
        // an imported GEDCOM file suggests its own name; otherwise the user chooses a new one
        String suggestion = file.isImported() ? ChronicleName.suggest(file.getFile().getFileName().toString()) : "";
        Optional<String> name = ChronicleNameDialog.ask(owner, false, suggestion, base);
        if (name.isEmpty()) {
            return false;
        }
        Path target = ChronicleName.file(base, name.get());
        boolean move = false;
        if (hasFile) {
            Boolean answer = askMove(name.get());
            if (answer == null) {
                return false;
            }
            move = answer;
        }
        Path previous = file.getFile();
        long started = System.nanoTime();
        boolean previousDeleted = true;
        try {
            if (move) {
                previousDeleted = file.moveTo(target);
            } else {
                file.saveAs(target);
            }
            logSaved(move ? "Moved to" : "Saved as", target, started);
        } catch (IOException e) {
            Dialogs.error(owner, e, "save.failed", "save.failedText", target);
            return false;
        }
        // The user chose the new file; further saves without asking.
        overwriteConfirmed = true;
        AppSettings.setLastFile(target.toFile());
        onSaved.run();
        if (!previousDeleted) {
            Log.warn("file", "Moved, but the previous file could not be deleted: " + Log.path(previous));
            Dialogs.ask(owner, Alert.AlertType.WARNING, Texts.get("chronicleName.movedTitle"),
                    Texts.get("chronicleName.notDeletedHeader"), Texts.get("chronicleName.notDeletedText", previous),
                    ButtonType.OK);
        } else if (move) {
            ChronicleNameDialog.showMoved(owner, name.get(), target.getParent());
        } else {
            ChronicleNameDialog.showCreated(owner, name.get(), target.getParent());
        }
        return true;
    }

    /**
     * Asks whether the open chronicle should be moved to its new name or copied there.
     *
     * @return {@code true} = move, {@code false} = copy, {@code null} = cancel
     */
    private Boolean askMove(String name) {
        ButtonType moveButton = Dialogs.button(Texts.get("chronicleName.move"), ButtonBar.ButtonData.YES);
        ButtonType copyButton = Dialogs.button(Texts.get("chronicleName.copy"), ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, Texts.get("chronicleName.saveTitle"),
                Texts.get("chronicleName.moveHeader", name), Texts.get("chronicleName.moveText", file.getFile()),
                moveButton, copyButton, Dialogs.cancelButton());
        if (result == moveButton) {
            return true;
        }
        return result == copyButton ? Boolean.FALSE : null;
    }

    /**
     * Asks whether to save when there are unsaved changes (or a GEDCOM file not yet saved as
     * a chronicle).
     *
     * @return {@code true} if it may continue (saved or discarded),
     * {@code false} on "Cancel" or if saving failed
     */
    boolean confirmUnsavedChanges() {
        if (!file.isModified()) {
            return true;
        }
        boolean imported = file.isImported();
        ButtonType saveButton = Dialogs.button(Texts.get(imported ? "save.asChronik" : "save.save"),
                ButtonBar.ButtonData.YES);
        // the order Save, Save as, Don't save, Cancel comes from the button kinds (YES, NO, OK_DONE, CANCEL_CLOSE)
        ButtonType discardButton = Dialogs.button(Texts.get("save.dontSave"), ButtonBar.ButtonData.OK_DONE);
        // "Save as" preselected, so an accidental Enter neither overwrites nor discards (user's wish); not offered
        // where "Save" already asks for a new file (imported GEDCOM file, new chronicle)
        boolean offerSaveAs = !imported && !file.isNew();
        ButtonType saveAsButton = Dialogs.button(Texts.get("menu.saveAs"), ButtonBar.ButtonData.NO);
        // the question for an imported GEDCOM file keeps its layout (user's decision): the file name as header
        String title = Texts.get(imported ? "recovery.title" : "save.title");
        String header = imported ? fileName() : Texts.get("save.askUnsavedHeader", fileName());
        String text = Texts.get(imported ? "save.askImported" : "save.askUnsaved");
        ButtonType cancel = Dialogs.cancelButton();
        ButtonType result = offerSaveAs
                ? Dialogs.askSafely(owner, Alert.AlertType.WARNING, title, header, text,
                saveAsButton, saveButton, saveAsButton, discardButton, cancel)
                : Dialogs.askSafely(owner, Alert.AlertType.WARNING, title, header, text,
                saveButton, saveButton, discardButton, cancel);
        if (result == saveButton) {
            return save();
        }
        if (result == saveAsButton) {
            return saveAs();
        }
        return result == discardButton;
    }

    /**
     * Asks on the first save whether the open file should be overwritten.
     *
     * @return {@code true} = overwrite, {@code false} = save as a new file,
     * {@code null} = cancel
     */
    private Boolean askOverwrite() {
        ButtonType overwriteButton = Dialogs.dangerButton(Texts.get("save.overwrite"), ButtonBar.ButtonData.YES);
        ButtonType newFileButton = Dialogs.button(Texts.get("save.asNewFile"), ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, Texts.get("save.overwriteTitle"),
                Texts.get("save.overwriteHeader", fileName()),
                Texts.get("save.overwriteText", file.getFile()),
                overwriteButton, newFileButton, Dialogs.cancelButton());
        if (result == overwriteButton) {
            return true;
        }
        return result == newFileButton ? Boolean.FALSE : null;
    }

    /** What "Save" does first. */
    enum Step {
        /** An imported GEDCOM file is never overwritten: it becomes a new chronicle (a new one gets its file). */
        SAVE_AS,
        /** The first save in this session asks whether to overwrite the open chronicle. */
        ASK_OVERWRITE,
        /** Overwriting was already confirmed. */
        SAVE
    }

    static Step firstStep(boolean imported, boolean overwriteConfirmed) {
        if (imported) {
            return Step.SAVE_AS;
        }
        return overwriteConfirmed ? Step.SAVE : Step.ASK_OVERWRITE;
    }

    private String fileName() {
        return displayName(file);
    }

    /** The file name, or "Untitled" for a new chronicle without a file. */
    static String displayName(ChronicleDocument file) {
        return file.getFile() == null ? Texts.get("main.untitled") : file.getFile().getFileName().toString();
    }
}
