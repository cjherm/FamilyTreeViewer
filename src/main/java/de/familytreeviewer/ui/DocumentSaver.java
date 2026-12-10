package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.ChronikDocument;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;

/**
 * Speichern einer geöffneten Datei mit allen Rückfragen: Überschreiben beim ersten Speichern und
 * ungespeicherte Änderungen. Gespeichert wird immer als Chronik; eine importierte GEDCOM-Datei
 * wird beim ersten Speichern zur Chronik (GEDCOM entsteht nur per Export).
 */
final class DocumentSaver {

    private final Window owner;
    private final ChronikDocument file;
    private final Runnable onSaved;
    /** Ob das Überschreiben der Datei in dieser Sitzung schon bestätigt wurde. */
    private boolean overwriteConfirmed;

    /** @param onSaved wird nach erfolgreichem Speichern aufgerufen */
    DocumentSaver(Window owner, ChronikDocument file, Runnable onSaved) {
        this.owner = owner;
        this.file = file;
        this.onSaved = onSaved;
    }

    /** Speichert in die geöffnete Chronik. @return {@code true}, wenn gespeichert wurde */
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

    /** Speichert als neue Chronik, die ab dann die geöffnete Datei ist. */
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
        // Die neue Datei wurde selbst gewählt; weiteres Speichern ohne Rückfrage.
        overwriteConfirmed = true;
        AppSettings.setLastFile(target);
        onSaved.run();
        return true;
    }

    /**
     * Fragt bei ungespeicherten Änderungen (oder einer noch nicht als Chronik gespeicherten
     * GEDCOM-Datei), ob gespeichert werden soll.
     *
     * @return {@code true}, wenn fortgefahren werden darf (gespeichert oder verworfen),
     * {@code false} bei „Abbrechen“ oder wenn das Speichern fehlschlug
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
     * Fragt beim ersten Speichern, ob die geöffnete Datei überschrieben werden soll.
     *
     * @return {@code true} = überschreiben, {@code false} = als neue Datei speichern,
     * {@code null} = abbrechen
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
     * Vorschlag für „Speichern unter“: bei einer importierten GEDCOM-Datei gleicher Name als
     * Chronik, bei einer Chronik „…_bearbeitet.chronik“, jeweils im selben Verzeichnis.
     */
    private File suggestedNewFile() {
        String suffix = file.isImported() ? "" : "_bearbeitet";
        return file.getFile().resolveSibling(baseName() + suffix + ChronikDocument.CHRONIK_EXTENSION).toFile();
    }

    /** Dateiname ohne Endung. */
    private String baseName() {
        String name = fileName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String fileName() {
        return file.getFile().getFileName().toString();
    }
}
