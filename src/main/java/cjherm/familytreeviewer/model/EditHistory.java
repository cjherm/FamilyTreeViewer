package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * History of changes for undo/redo.
 * <p>
 * Every change stores an exact copy of all affected GEDCOM nodes before and after the change.
 * Undo/redo restores these copies, so that data the application does not show comes back
 * unchanged as well.
 */
public final class EditHistory {

    /** Default for the maximum number of steps that can be undone. */
    public static final int MAX_UNDO_STEPS = 20;

    /** State of a node before and after a change. */
    record NodeChange(GedcomNode node, GedcomNode before, GedcomNode after) {
    }

    /**
     * One change.
     *
     * @param id          unique number of the state after this change
     * @param description what the step changed (the UI makes the text)
     * @param person      the edited person (shown after redo), or {@code null} for changes
     *                    that do not concern a particular person
     * @param undoPerson  the person shown after undo (e.g. the deleted person again), or {@code null}
     * @param affected    all persons whose data changed (they are reloaded)
     * @param dataBefore  additional data (images) before the change, or {@code null} if unchanged
     * @param dataAfter   additional data after the change, or {@code null} if unchanged
     * @param records     the list of records before and after the change (persons or families added or removed),
     *                    or {@code null} if it is unchanged
     */
    record Change(long id, EditDescription description, List<NodeChange> nodes, Person person, Person undoPerson,
                  List<Person> affected,
                  ChronicleData dataBefore, ChronicleData dataAfter, RecordList records) {
    }

    /** The records of the file before and after a change that added or removed records. */
    record RecordList(List<GedcomNode> before, List<GedcomNode> after) {
    }

    private final Deque<Change> undoStack = new ArrayDeque<>();
    private final Deque<Change> redoStack = new ArrayDeque<>();
    private int maxSteps = MAX_UNDO_STEPS;
    private long nextId = 1;
    /** State that existed before the oldest change still stored. */
    private long baseState = 0;

    /**
     * Stores a completed change as a new undo step (parameters see {@link Change});
     * discards all redo steps.
     */
    void record(EditDescription description, List<NodeChange> nodes, Person person, Person undoPerson,
                List<Person> affected, ChronicleData dataBefore, ChronicleData dataAfter, RecordList records) {
        Change change = new Change(nextId++, description, nodes, person, undoPerson, affected, dataBefore, dataAfter,
                records);
        undoStack.push(change);
        redoStack.clear();
        trim();
    }

    int getMaxSteps() {
        return maxSteps;
    }

    /** Changes the maximum number of steps; the oldest surplus steps are discarded. */
    void setMaxSteps(int maxSteps) {
        if (maxSteps < 1) {
            throw new IllegalArgumentException("At least one step required: " + maxSteps);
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

    /** Identifier of the current state; the same identifier means the same content. */
    long currentState() {
        return undoStack.isEmpty() ? baseState : undoStack.peek().id();
    }

    boolean canUndo() {
        return !undoStack.isEmpty();
    }

    boolean canRedo() {
        return !redoStack.isEmpty();
    }

    EditDescription undoDescription() {
        return canUndo() ? undoStack.peek().description() : null;
    }

    EditDescription redoDescription() {
        return canRedo() ? redoStack.peek().description() : null;
    }

    Change undo() {
        Change change = undoStack.pop();
        change.nodes().forEach(n -> n.node().restoreFrom(n.before()));
        redoStack.push(change);
        return change;
    }

    /**
     * Undoes everything after {@code state}, an identifier from {@link #currentState()}. The steps can be redone,
     * unless some of them were already discarded because there were too many.
     */
    void undoTo(long state) {
        while (canUndo() && currentState() > state) {
            undo();
        }
        if (currentState() != state) {
            baseState = state;
            redoStack.clear();
        }
    }

    Change redo() {
        Change change = redoStack.pop();
        change.nodes().forEach(n -> n.node().restoreFrom(n.after()));
        undoStack.push(change);
        return change;
    }
}
