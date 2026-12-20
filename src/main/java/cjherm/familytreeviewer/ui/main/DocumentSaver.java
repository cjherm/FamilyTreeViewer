package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Saving an open file with all prompts: overwriting on the first save and unsaved changes.
 * It always saves as a chronicle; an imported GEDCOM file becomes a chronicle on the first save
 * (GEDCOM is only created by export).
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

    /** Saves as a new chronicle, which is the open file from then on. */
    boolean saveAs() {
        File target = ChronicleFileChooser.showSaveDialog(owner, suggestedNewFile());
        if (target == null) {
            return false;
        }
        long started = System.nanoTime();
        try {
            file.saveAs(target.toPath());
            logSaved("Saved as", target.toPath(), started);
        } catch (IOException e) {
            Dialogs.error(owner, e, "save.failed", "save.failedText", target);
            return false;
        }
        // The user chose the new file; further saves without asking.
        overwriteConfirmed = true;
        AppSettings.setLastFile(target);
        onSaved.run();
        return true;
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

    /**
     * Suggestion for "save as": for an imported GEDCOM file the same name as a chronicle, for a
     * chronicle "…_edited.chronik" (suffix from the texts), each in the same directory.
     */
    private File suggestedNewFile() {
        if (file.isNew()) {
            // only the name: the file chooser opens in the folder used last
            return new File(Texts.get("save.newFileName") + ChronicleDocument.CHRONICLE_EXTENSION);
        }
        return suggestedNewFile(file.getFile(), file.isImported(), Texts.get("save.editedSuffix")).toFile();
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

    /**
     * Suggestion for "save as" in the same directory: an imported file keeps its name, a chronicle gets the
     * suffix; always with the chronicle extension.
     */
    static Path suggestedNewFile(Path file, boolean imported, String editedSuffix) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String baseName = dot > 0 ? name.substring(0, dot) : name;
        return file.resolveSibling(baseName + (imported ? "" : editedSuffix) + ChronicleDocument.CHRONICLE_EXTENSION);
    }

    private String fileName() {
        return displayName(file);
    }

    /** The file name, or "Untitled" for a new chronicle without a file. */
    static String displayName(ChronicleDocument file) {
        return file.getFile() == null ? Texts.get("main.untitled") : file.getFile().getFileName().toString();
    }
}
