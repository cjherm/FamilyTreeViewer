package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.AppSettings;
import cjherm.familytreeviewer.model.ChronikDocument;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;

/**
 * Saving an open file with all prompts: overwriting on the first save and unsaved changes.
 * It always saves as a chronik; an imported GEDCOM file becomes a chronik on the first save
 * (GEDCOM is only created by export).
 */
final class DocumentSaver {

    private final Window owner;
    private final ChronikDocument file;
    private final Runnable onSaved;
    /** Whether overwriting the file was already confirmed in this session. */
    private boolean overwriteConfirmed;

    /** @param onSaved called after a successful save */
    DocumentSaver(Window owner, ChronikDocument file, Runnable onSaved) {
        this.owner = owner;
        this.file = file;
        this.onSaved = onSaved;
    }

    /** Saves to the open chronik. @return {@code true} if it was saved */
    boolean save() {
        if (file.isImported()) {
            return saveAs();
        }
        if (!overwriteConfirmed) {
            Boolean overwrite = askOverwrite();
            if (overwrite == null) {
                return false;
            }
            if (!overwrite) {
                return saveAs();
            }
        }
        try {
            file.save();
        } catch (IOException e) {
            Dialogs.error(owner, "Speichern fehlgeschlagen",
                    "Die Datei " + file.getFile() + " konnte nicht gespeichert werden.", e);
            return false;
        }
        overwriteConfirmed = true;
        onSaved.run();
        return true;
    }

    /** Saves as a new chronik, which is the open file from then on. */
    boolean saveAs() {
        File target = ChronikFileChooser.showSaveDialog(owner, suggestedNewFile());
        if (target == null) {
            return false;
        }
        try {
            file.saveAs(target.toPath());
        } catch (IOException e) {
            Dialogs.error(owner, "Speichern fehlgeschlagen",
                    "Die Datei " + target + " konnte nicht gespeichert werden.", e);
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
     * a chronik).
     *
     * @return {@code true} if it may continue (saved or discarded),
     * {@code false} on "Abbrechen" or if saving failed
     */
    boolean confirmUnsavedChanges() {
        if (!file.isModified()) {
            return true;
        }
        String text = file.isImported()
                ? "Die GEDCOM-Datei wurde noch nicht als Chronik gespeichert. Soll sie jetzt als Chronik "
                        + "gespeichert werden?"
                : "Es gibt ungespeicherte Änderungen. Sollen sie gespeichert werden?";
        ButtonType saveButton = Dialogs.button(file.isImported() ? "Als Chronik speichern …" : "Speichern",
                ButtonBar.ButtonData.YES);
        ButtonType discardButton = Dialogs.button("Nicht speichern", ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.WARNING, "Ungespeicherte Änderungen", fileName(),
                text, saveButton, discardButton, Dialogs.cancelButton());
        if (result == saveButton) {
            return save();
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
        ButtonType overwriteButton = Dialogs.button("Überschreiben", ButtonBar.ButtonData.YES);
        ButtonType newFileButton = Dialogs.button("Als neue Datei speichern …", ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, "Datei überschreiben?",
                fileName() + " überschreiben?",
                "Soll die Datei mit den Änderungen überschrieben werden?\n" + file.getFile(),
                overwriteButton, newFileButton, Dialogs.cancelButton());
        if (result == overwriteButton) {
            return true;
        }
        return result == newFileButton ? Boolean.FALSE : null;
    }

    /**
     * Suggestion for "save as": for an imported GEDCOM file the same name as a chronik, for a
     * chronik "…_bearbeitet.chronik", each in the same directory.
     */
    private File suggestedNewFile() {
        String suffix = file.isImported() ? "" : "_bearbeitet";
        return file.getFile().resolveSibling(baseName() + suffix + ChronikDocument.CHRONIK_EXTENSION).toFile();
    }

    /** File name without extension. */
    private String baseName() {
        String name = fileName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String fileName() {
        return file.getFile().getFileName().toString();
    }
}
