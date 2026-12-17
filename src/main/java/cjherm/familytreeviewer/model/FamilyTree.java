package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.gedcom.GedcomParser;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Persons and families of a GEDCOM file, linked to each other.
 */
public final class FamilyTree {

    private final List<GedcomNode> records;
    private final Map<String, Person> persons = new LinkedHashMap<>();
    private final Map<String, Family> families = new LinkedHashMap<>();
    private final Map<String, GedcomNode> noteRecords = new HashMap<>();
    private final EditHistory history = new EditHistory();
    /** Additional data of the chronicle (images); part of the undo history. */
    private final ChronicleData chronicleData = new ChronicleData();
    /** State (see {@link EditHistory#currentState()}) of the last saved version. */
    private long savedState = 0;

    private FamilyTree(List<GedcomNode> records) {
        this.records = records;
        build();
    }

    public static FamilyTree load(Path file) throws IOException, GedcomParseException {
        return new FamilyTree(new GedcomParser().parse(file));
    }

    public static FamilyTree of(List<GedcomNode> records) {
        return new FamilyTree(records);
    }

    private void build() {
        for (GedcomNode record : records) {
            if (record.getTag().equals("NOTE") && record.getXref() != null) {
                noteRecords.put(record.getXref(), record);
            }
        }

        for (GedcomNode record : records) {
            if (record.getTag().equals("INDI") && record.getXref() != null) {
                persons.put(record.getXref(), new Person(record, resolveNotes(record)));
            }
        }

        for (GedcomNode record : records) {
            if (record.getTag().equals("FAM") && record.getXref() != null) {
                families.put(record.getXref(), new Family(record));
            }
        }
        relink();
    }

    /** Rebuilds all links between persons and families from the GEDCOM data. */
    private void relink() {
        persons.values().forEach(Person::clearFamilies);
        families.values().forEach(Family::clearMembers);
        for (Family family : families.values()) {
            GedcomNode record = family.getNode();
            Person husband = persons.get(record.childValue("HUSB"));
            if (husband != null) {
                family.setHusband(husband);
                husband.addSpouseFamily(family);
            }
            Person wife = persons.get(record.childValue("WIFE"));
            if (wife != null) {
                family.setWife(wife);
                wife.addSpouseFamily(family);
            }
            for (GedcomNode chil : record.children("CHIL")) {
                Person child = persons.get(chil.getValue());
                if (child != null) {
                    family.addChild(child);
                    child.addParentFamily(family);
                }
            }
        }
    }

    private List<Note> resolveNotes(GedcomNode record) {
        List<Note> notes = new ArrayList<>();
        for (GedcomNode note : record.children("NOTE")) {
            GedcomNode referenced = noteRecords.get(note.getValue());
            GedcomNode text = referenced != null ? referenced : note;
            if (!text.getValue().isBlank()) {
                notes.add(new Note(note, text));
            }
        }
        return notes;
    }

    // --- Editing --------------------------------------------------------

    /** {@code true} if something was changed since loading or the last save. */
    public boolean isModified() {
        return history.currentState() != savedState;
    }

    /** Marks the current state as saved. */
    public void markSaved() {
        savedState = history.currentState();
    }

    /** Marks the current state as unsaved (e.g. after a recovery). */
    public void markUnsaved() {
        savedState = Long.MIN_VALUE;
    }

    // --- Undo / redo -----------------------------------------

    public boolean canUndo() {
        return history.canUndo();
    }

    public int getMaxUndoSteps() {
        return history.getMaxSteps();
    }

    /** Changes the maximum number of undo steps; the oldest surplus steps are discarded. */
    public void setMaxUndoSteps(int maxSteps) {
        history.setMaxSteps(maxSteps);
    }

    public boolean canRedo() {
        return history.canRedo();
    }

    /** Description of the change {@link #undo()} would revert, or {@code null}. */
    public EditDescription getUndoDescription() {
        return history.undoDescription();
    }

    /** Description of the change {@link #redo()} would repeat, or {@code null}. */
    public EditDescription getRedoDescription() {
        return history.redoDescription();
    }

    /** Reverts the last change. @return the edited person, or {@code null} */
    public Person undo() {
        EditHistory.Change change = history.undo();
        if (change.dataBefore() != null) {
            chronicleData.restoreFrom(change.dataBefore());
        }
        reload(change.affected());
        return change.person();
    }

    /** Repeats the change reverted last. @return the edited person, or {@code null} */
    public Person redo() {
        EditHistory.Change change = history.redo();
        if (change.dataAfter() != null) {
            chronicleData.restoreFrom(change.dataAfter());
        }
        reload(change.affected());
        return change.person();
    }

    // --- Images -------------------------------------------------------------

    /** Additional data of the chronicle (images with tags). Only change it via {@link #editMedia}. */
    public ChronicleData getChronicleData() {
        return chronicleData;
    }

    /**
     * Changes images or tags as one undo step.
     *
     * @param description text for the undo/redo tooltips, built by the UI, e.g. "Remove tag"
     * @return {@code false} if nothing changed
     */
    public boolean editMedia(String description, Consumer<ChronicleData> edit) {
        Edit step = new Edit();
        step.touchData();
        edit.accept(chronicleData);
        if (step.dataUnchanged()) {
            return false;
        }
        step.record(new EditDescription.Text(description), null, List.of());
        return true;
    }

    private void reload(List<Person> affected) {
        affected.forEach(p -> p.load(resolveNotes(p.getNode())));
        relink();
    }

    /** Nodes an edit of the person can change: the person and linked notes. */
    private List<GedcomNode> nodesOf(Person person) {
        List<GedcomNode> nodes = new ArrayList<>();
        nodes.add(person.getNode());
        for (GedcomNode note : person.getNode().children("NOTE")) {
            GedcomNode record = noteRecords.get(note.getValue());
            if (record != null && !nodes.contains(record)) {
                nodes.add(record);
            }
        }
        return nodes;
    }

    // --- Conflicts ------------------------------------------------------------

    /**
     * Conflicts that {@code data} would newly create: "no children/siblings" is newly set
     * although such entries exist. Flags that were already set before are not reported again.
     */
    public List<Conflict> findNewConflicts(Person person, PersonData data) {
        List<Conflict> conflicts = new ArrayList<>();
        if (data.noChildren() && !person.hasNoChildrenFlag() && !person.getChildren().isEmpty()) {
            conflicts.add(new Conflict(Conflict.Type.NO_CHILDREN, person, person.getChildren()));
        }
        if (data.noSiblings() && !person.hasNoSiblingsFlag() && !person.getSiblings().isEmpty()) {
            conflicts.add(new Conflict(Conflict.Type.NO_SIBLINGS, person, person.getSiblings()));
        }
        return conflicts;
    }

    // --- Editing persons ---------------------------------------------------

    /**
     * Writes the data into the person's GEDCOM data and reloads it.
     * Contradictions are kept (see {@link Conflict.Resolution#KEEP_BOTH}).
     *
     * @return {@code false} if nothing changed (then everything stays as it was)
     */
    public boolean updatePerson(Person person, PersonData data) {
        return updatePerson(person, data, Set.of());
    }

    /**
     * Like {@link #updatePerson(Person, PersonData)}; in addition, the contradicting links are
     * removed for the given conflict types ({@link Conflict.Resolution#FLAG_IS_RIGHT}):
     * <ul>
     *   <li>{@code NO_CHILDREN}: the children are removed from the person's families
     *       (and thus from the partner as well).</li>
     *   <li>{@code NO_SIBLINGS}: the siblings are removed from the parents' family.</li>
     * </ul>
     * All of it is a single undo step.
     */
    public boolean updatePerson(Person person, PersonData data, Set<Conflict.Type> removeConflictingLinks) {
        return updatePerson(person, data, removeConflictingLinks, null);
    }

    /**
     * Like {@link #updatePerson(Person, PersonData, Set)}; in addition, the images are changed
     * in the same undo step (e.g. new images of the person added).
     *
     * @param imageEdit change to the images, or {@code null}
     */
    public boolean updatePerson(Person person, PersonData data, Set<Conflict.Type> removeConflictingLinks,
                                Consumer<ChronicleData> imageEdit) {
        if (PersonData.of(person).equals(data) && removeConflictingLinks.isEmpty() && imageEdit == null) {
            return false;
        }
        List<LinkRemoval> removals = linkRemovals(person, removeConflictingLinks);
        Edit step = new Edit();
        nodesOf(person).forEach(step::touch);
        // engagement, marriage and divorce live in the family records
        person.getSpouseFamilies().forEach(f -> step.touch(f.getNode()));
        List<Person> affected = new ArrayList<>(List.of(person));
        for (LinkRemoval r : removals) {
            step.touch(r.family().getNode());
            step.touch(r.child().getNode());
            if (!affected.contains(r.child())) {
                affected.add(r.child());
            }
        }
        if (imageEdit != null) {
            step.touchData();
        }

        PersonWriter.write(person, data);
        for (LinkRemoval r : removals) {
            removeLink(r.family().getNode(), "CHIL", r.child().getId());
            removeLink(r.child().getNode(), "FAMC", r.family().getId());
        }
        if (imageEdit != null) {
            imageEdit.accept(chronicleData);
        }

        reload(affected);
        step.record(new EditDescription.EditPerson(person.getFullName()), person, List.copyOf(affected));
        return true;
    }

    /** Number of persons with a name day. */
    public long countNameDays() {
        return persons.values().stream().filter(p -> p.getNameDay() != null).count();
    }

    /**
     * Removes the name days of all persons as one undo step.
     *
     * @return {@code false} if no person had a name day
     */
    public boolean removeNameDays() {
        List<Person> affected = persons.values().stream().filter(p -> p.getNameDay() != null).toList();
        if (affected.isEmpty()) {
            return false;
        }
        Edit step = new Edit();
        affected.forEach(p -> step.touch(p.getNode()));
        affected.forEach(p -> p.getNode().child(Person.NAME_DAY_TAG).ifPresent(p.getNode()::removeChild));
        reload(affected);
        step.record(new EditDescription.RemoveNameDays(), null, affected);
        return true;
    }

    /** Like {@link #setPlaceCoordinates(Map)} for one place. */
    public boolean setPlaceCoordinates(String place, double latitude, double longitude) {
        return setPlaceCoordinates(Map.of(place, new Coordinates(latitude, longitude)));
    }

    /**
     * Adds coordinates to all events (of persons and families) whose place is exactly one of
     * the places and that have none yet ({@code PLAC → MAP → LATI/LONG}, GEDCOM 5.5.1).
     * One undo step for all places together.
     *
     * @return {@code false} if no event was affected
     */
    public boolean setPlaceCoordinates(Map<String, Coordinates> places) {
        Map<String, Coordinates> wanted = new HashMap<>();
        places.forEach((place, point) -> wanted.put(place.trim(), point));
        List<GedcomNode> records = new ArrayList<>();
        persons.values().forEach(p -> records.add(p.getNode()));
        families.values().forEach(f -> records.add(f.getNode()));
        Edit step = new Edit();
        for (GedcomNode record : records) {
            for (GedcomNode event : record.getChildren()) {
                GedcomNode plac = event.child("PLAC").orElse(null);
                Coordinates point = plac == null ? null : wanted.get(plac.getValue().trim());
                if (point != null && plac.child("MAP").isEmpty()) {
                    step.touch(record);
                    GedcomNode map = plac.addChild("MAP", "");
                    map.addChild("LATI", coordinate(point.latitude(), 'N', 'S'));
                    map.addChild("LONG", coordinate(point.longitude(), 'E', 'W'));
                }
            }
        }
        if (step.nodesUnchanged()) {
            return false;
        }
        List<Person> affected = persons.values().stream().filter(p -> step.touches(p.getNode())).toList();
        reload(persons.values().stream().toList());
        EditDescription description = new EditDescription.PlaceCoordinates(
                wanted.size() == 1 ? wanted.keySet().iterator().next() : null, wanted.size());
        step.record(description, null, affected);
        return true;
    }

    /** GEDCOM coordinate, e.g. {@code N48.40108}. */
    private static String coordinate(double value, char positive, char negative) {
        return (value < 0 ? negative : positive) + String.format(java.util.Locale.ROOT, "%.5f", Math.abs(value));
    }

    /** A child to be removed from a family. */
    private record LinkRemoval(Family family, Person child) {
    }

    private static List<LinkRemoval> linkRemovals(Person person, Set<Conflict.Type> types) {
        List<LinkRemoval> removals = new ArrayList<>();
        if (types.contains(Conflict.Type.NO_CHILDREN)) {
            for (Family family : person.getSpouseFamilies()) {
                family.getChildren().forEach(c -> removals.add(new LinkRemoval(family, c)));
            }
        }
        if (types.contains(Conflict.Type.NO_SIBLINGS)) {
            for (Family family : person.getParentFamilies()) {
                family.getChildren().stream()
                        .filter(c -> c != person)
                        .forEach(c -> removals.add(new LinkRemoval(family, c)));
            }
        }
        return removals;
    }

    private static void removeLink(GedcomNode node, String tag, String target) {
        node.children(tag).stream()
                .filter(n -> n.getValue().trim().equals(target))
                .forEach(node::removeChild);
    }

    /**
     * One undo step being made: {@link #touch} every node (and with {@link #touchData} the chronicle data) <em>before
     * </em> changing it, then change them and {@link #record} the step. Undo restores the copies taken by touch.
     */
    private final class Edit {
        private final List<GedcomNode> nodes = new ArrayList<>();
        private final List<GedcomNode> before = new ArrayList<>();
        private ChronicleData dataBefore;

        /** Keeps a copy of {@code node} as it is now (only the first time for the same node). */
        void touch(GedcomNode node) {
            if (!touches(node)) {
                nodes.add(node);
                before.add(node.deepCopy());
            }
        }

        /** Keeps a copy of the chronicle data as it is now. */
        void touchData() {
            if (dataBefore == null) {
                dataBefore = chronicleData.copy();
            }
        }

        boolean touches(GedcomNode node) {
            return nodes.stream().anyMatch(n -> n == node);
        }

        boolean nodesUnchanged() {
            return nodes.isEmpty();
        }

        boolean dataUnchanged() {
            return dataBefore == null || dataBefore.equals(chronicleData);
        }

        /**
         * Stores the step in the history.
         *
         * @param person   the edited person (shown afterwards), or {@code null}
         * @param affected all persons whose data changed (reloaded on undo/redo)
         */
        void record(EditDescription description, Person person, List<Person> affected) {
            List<EditHistory.NodeChange> changes = new ArrayList<>();
            for (int i = 0; i < nodes.size(); i++) {
                changes.add(new EditHistory.NodeChange(nodes.get(i), before.get(i), nodes.get(i).deepCopy()));
            }
            history.record(description, changes, person, affected, dataBefore,
                    dataBefore != null ? chronicleData.copy() : null);
        }
    }

    /** All records of the file in original order. */
    public List<GedcomNode> getRecords() {
        return Collections.unmodifiableList(records);
    }

    public Collection<Person> getPersons() {
        return Collections.unmodifiableCollection(persons.values());
    }

    public Collection<Family> getFamilies() {
        return Collections.unmodifiableCollection(families.values());
    }

    public Person getPerson(String id) {
        return persons.get(id);
    }

    Family getFamily(String id) {
        return families.get(id);
    }
}
