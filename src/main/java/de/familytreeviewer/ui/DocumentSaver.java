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
 * Speichern einer geöffneten Datei mit allen Rückfragen: Überschreiben beim ersten Speichern,
 * Verlust von Chronik-Angaben beim Speichern als GEDCOM und ungespeicherte Änderungen.
 */
final class DocumentSaver {

    private enum GedcomChoice { GEDCOM, CHRONIK, CANCEL }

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

    /** Speichert in die geöffnete Datei. @return {@code true}, wenn gespeichert wurde */
    boolean save() {
        if (!overwriteConfirmed) {
            Boolean overwrite = askOverwrite();
            if (overwrite == null) {
                return false;
            }
            if (!overwrite) {
                return saveAs();
            }
        }
        if (file.getFormat() == ChronikDocument.Format.GEDCOM && file.hasChronikContent()) {
            GedcomChoice choice = confirmGedcomLoss();
            if (choice != GedcomChoice.GEDCOM) {
                return choice == GedcomChoice.CHRONIK && saveAs();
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

    /**
     * Speichert in eine neue Datei (Chronik oder GEDCOM), die ab dann die geöffnete Datei ist.
     * Vorgeschlagen wird immer eine Chronik.
     */
    boolean saveAs() {
        ChronikFileChooser.Target target =
                ChronikFileChooser.showSaveDialog(owner, suggestedNewFile(), ChronikDocument.Format.CHRONIK);
        if (target == null) {
            return false;
        }
        if (target.format() == ChronikDocument.Format.GEDCOM && file.hasChronikContent()) {
            GedcomChoice choice = confirmGedcomLoss();
            if (choice != GedcomChoice.GEDCOM) {
                return choice == GedcomChoice.CHRONIK && saveAs();
            }
        }
        try {
            file.saveAs(target.file().toPath(), target.format());
        } catch (IOException e) {
            Dialogs.error(owner, "Speichern fehlgeschlagen",
                    "Die Datei " + target.file() + " konnte nicht gespeichert werden.", e);
            return false;
        }
        // Die neue Datei wurde selbst gewählt; weiteres Speichern ohne Rückfrage.
        overwriteConfirmed = true;
        AppSettings.setLastFile(target.file());
        onSaved.run();
        return true;
    }

    /**
     * Fragt bei ungespeicherten Änderungen, ob gespeichert werden soll.
     *
     * @return {@code true}, wenn fortgefahren werden darf (gespeichert oder verworfen),
     * {@code false} bei „Abbrechen“ oder wenn das Speichern fehlschlug
     */
    boolean confirmUnsavedChanges() {
        if (!file.isModified()) {
            return true;
        }
        ButtonType saveButton = Dialogs.button("Speichern", ButtonBar.ButtonData.YES);
        ButtonType discardButton = Dialogs.button("Nicht speichern", ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.WARNING, "Ungespeicherte Änderungen", fileName(),
                "Es gibt ungespeicherte Änderungen. Sollen sie gespeichert werden?",
                saveButton, discardButton, Dialogs.cancelButton());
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

    /** Warnt, dass beim Speichern als GEDCOM die Zusatzangaben der Chronik verloren gehen. */
    private GedcomChoice confirmGedcomLoss() {
        ButtonType gedcomButton = Dialogs.button("Trotzdem als GEDCOM speichern", ButtonBar.ButtonData.LEFT);
        ButtonType chronikButton = Dialogs.button("Als Chronik speichern …", ButtonBar.ButtonData.YES);

        int imageCount = file.getData().getImages().size();
        String images = imageCount == 0 ? ""
                : " (diese Chronik enthält " + Styles.count(imageCount, "Mediendatei", "Mediendateien") + ")";
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.WARNING,
                "Zusätzliche Informationen gehen verloren", "Als GEDCOM speichern?",
                "Eine GEDCOM-Datei enthält nur den Stammbaum. Zusätzliche Informationen der "
                        + "Chronik, z. B. Bilder, Audio, Videos, Markierungen und Porträts" + images
                        + ", gehen dabei verloren.\n\n"
                        + "Um alles zu behalten, als Chronik (*.chronik) speichern.",
                gedcomButton, chronikButton, Dialogs.cancelButton());
        if (result == gedcomButton) {
            return GedcomChoice.GEDCOM;
        }
        return result == chronikButton ? GedcomChoice.CHRONIK : GedcomChoice.CANCEL;
    }

    /**
     * Vorschlag für „Speichern unter“: bei einer GEDCOM-Datei gleicher Name als Chronik,
     * bei einer Chronik „…_bearbeitet.chronik“, jeweils im selben Verzeichnis.
     */
    private File suggestedNewFile() {
        String name = fileName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String suffix = file.getFormat() == ChronikDocument.Format.CHRONIK ? "_bearbeitet" : "";
        return file.getFile().resolveSibling(base + suffix + ChronikDocument.CHRONIK_EXTENSION).toFile();
    }

    private String fileName() {
        return file.getFile().getFileName().toString();
    }
}
