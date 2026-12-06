package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Verlauf der Änderungen für Rückgängig/Wiederholen.
 * <p>
 * Jede Änderung speichert für alle betroffenen GEDCOM-Knoten eine exakte Kopie vor und
 * nach der Änderung. Rückgängig/Wiederholen stellt diese Kopien wieder her, sodass auch
 * Angaben, die die Anwendung nicht anzeigt, unverändert zurückkommen.
 */
public final class EditHistory {

    /** Standardwert für die maximale Anzahl an Schritten, die rückgängig gemacht werden können. */
    public static final int MAX_UNDO_STEPS = 20;

    /** Zustand eines Knotens vor und nach einer Änderung. */
    record NodeChange(GedcomNode node, GedcomNode before, GedcomNode after) {
    }

    /**
     * Eine Änderung.
     *
     * @param id          eindeutige Nummer des Zustands nach dieser Änderung
     * @param description Beschreibung für das Menü, z. B. „„Karl Müller“ bearbeiten“
     * @param person      die bearbeitete Person (wird danach angezeigt), oder {@code null}
     *                    bei Änderungen, die keine bestimmte Person betreffen
     * @param affected    alle Personen, deren Daten sich geändert haben (werden neu eingelesen)
     * @param dataBefore  Zusatzangaben (Bilder) vor der Änderung, oder {@code null}, wenn unverändert
     * @param dataAfter   Zusatzangaben nach der Änderung, oder {@code null}, wenn unverändert
     */
    record Change(long id, String description, List<NodeChange> nodes, Person person, List<Person> affected,
                  ChronikData dataBefore, ChronikData dataAfter) {
    }

    private final Deque<Change> undoStack = new ArrayDeque<>();
    private final Deque<Change> redoStack = new ArrayDeque<>();
    private int maxSteps = MAX_UNDO_STEPS;
    private long nextId = 1;
    /** Zustand, der vor der ältesten noch gespeicherten Änderung bestand. */
    private long baseState = 0;

    /**
     * Speichert eine durchgeführte Änderung als neuen Rückgängig-Schritt
     * (Parameter siehe {@link Change}); verwirft alle Wiederholen-Schritte.
     */
    void record(String description, List<NodeChange> nodes, Person person, List<Person> affected,
                ChronikData dataBefore, ChronikData dataAfter) {
        Change change = new Change(nextId++, description, nodes, person, affected, dataBefore, dataAfter);
        undoStack.push(change);
        redoStack.clear();
        trim();
    }

    int getMaxSteps() {
        return maxSteps;
    }

    /** Ändert die maximale Schrittzahl; überzählige älteste Schritte werden verworfen. */
    void setMaxSteps(int maxSteps) {
        if (maxSteps < 1) {
            throw new IllegalArgumentException("Mindestens ein Schritt erforderlich: " + maxSteps);
        }
        this.maxSteps = maxSteps;
        trim();
    }

    private void trim() {
        while (undoStack.size() > maxSteps) {
            baseState = undoStack.removeLast().id();
        }
        while (redoStack.size() > maxSteps) {
            redoStack.removeLast();
        }
    }

    /** Kennung des aktuellen Zustands; gleich bleibende Kennung = gleicher Inhalt. */
    long currentState() {
        return undoStack.isEmpty() ? baseState : undoStack.peek().id();
    }

    boolean canUndo() {
        return !undoStack.isEmpty();
    }

    boolean canRedo() {
        return !redoStack.isEmpty();
    }

    String undoDescription() {
        return canUndo() ? undoStack.peek().description() : null;
    }

    String redoDescription() {
        return canRedo() ? redoStack.peek().description() : null;
    }

    Change undo() {
        Change change = undoStack.pop();
        change.nodes().forEach(n -> n.node().restoreFrom(n.before()));
        redoStack.push(change);
        return change;
    }

    Change redo() {
        Change change = redoStack.pop();
        change.nodes().forEach(n -> n.node().restoreFrom(n.after()));
        undoStack.push(change);
        return change;
    }
}
