package de.familytreeviewer.ui;

import de.familytreeviewer.model.Autosave;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Rückfrage beim Öffnen, wenn es ungespeicherte Änderungen aus einer früheren Sitzung gibt
 * (z. B. nach einem Absturz), mit Zeitpunkten, damit der Unterschied abschätzbar ist.
 */
public final class RecoveryPrompt {

    public enum Choice { RESTORE, DISCARD, CANCEL }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'");

    private RecoveryPrompt() {
    }

    public static Choice ask(Window owner, Path file, Autosave.Recovery recovery) {
        String name = file.getFileName().toString();
        StringBuilder text = new StringBuilder("FamilyTreeViewer wurde beendet, ohne dass alle Änderungen an „")
                .append(name).append("“ gespeichert wurden.\n\n")
                .append("Letzte ungespeicherte Änderung:  ").append(format(recovery.changedAt())).append('\n');
        if (recovery.savedAt() != null) {
            text.append("Datei zuletzt gespeichert:  ").append(format(recovery.savedAt())).append("\n\n")
                    .append("Die Änderungen sind ").append(difference(recovery.savedAt(), recovery.changedAt()))
                    .append(" neuer als die gespeicherte Datei.");
        } else {
            text.append("\nDie Datei selbst ist nicht mehr vorhanden.");
        }
        text.append("\n\nWiederhergestellte Änderungen gelten als ungespeichert. „Rückgängig“ reicht nicht "
                + "über den Absturz hinaus. „Verwerfen“ löscht die Änderungen endgültig.");

        ButtonType restore = Dialogs.button("Wiederherstellen", ButtonBar.ButtonData.YES);
        ButtonType discard = Dialogs.button("Verwerfen", ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.WARNING, "Ungespeicherte Änderungen gefunden",
                "Ungespeicherte Änderungen wiederherstellen?", text.toString(),
                restore, discard, Dialogs.cancelButton());
        if (result == restore) {
            return Choice.RESTORE;
        }
        return result == discard ? Choice.DISCARD : Choice.CANCEL;
    }

    private static String format(Instant instant) {
        return TIME.format(instant.atZone(ZoneId.systemDefault()));
    }

    /** „3 Stunden und 12 Minuten“, „2 Tage und 1 Stunde“, „weniger als eine Minute“. */
    static String difference(Instant from, Instant to) {
        Duration d = Duration.between(from, to);
        if (d.toMinutes() < 1) {
            return "weniger als eine Minute";
        }
        List<String> parts = new ArrayList<>();
        long days = d.toDays();
        long hours = d.toHoursPart();
        long minutes = d.toMinutesPart();
        if (days > 0) {
            parts.add(Styles.count((int) Math.min(days, Integer.MAX_VALUE), "Tag", "Tage"));
        }
        if (hours > 0) {
            parts.add(Styles.count((int) hours, "Stunde", "Stunden"));
        }
        if (minutes > 0 && days == 0) {
            parts.add(Styles.count((int) minutes, "Minute", "Minuten"));
        }
        return String.join(" und ", parts);
    }
}
