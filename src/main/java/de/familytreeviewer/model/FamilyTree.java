package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;
import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.gedcom.GedcomParser;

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
 * Personen und Familien einer GEDCOM-Datei, untereinander verknüpft.
 */
public final class FamilyTree {

    private final List<GedcomNode> records;
    private final Map<String, Person> persons = new LinkedHashMap<>();
    private final Map<String, Family> families = new LinkedHashMap<>();
    private final Map<String, GedcomNode> noteRecords = new HashMap<>();
    private final EditHistory history = new EditHistory();
    /** Zusatzangaben der Chronik (Bilder); gehören zum Verlauf für Rückgängig. */
    private final ChronikData chronikData = new ChronikData();
    /** Zustand (siehe {@link EditHistory#currentState()}) der zuletzt gespeicherten Fassung. */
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

    /** Baut alle Verknüpfungen zwischen Personen und Familien neu aus den GEDCOM-Daten auf. */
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

    // --- Bearbeiten --------------------------------------------------------

    /** {@code true}, wenn seit dem Laden bzw. letzten Speichern etwas geändert wurde. */
    public boolean isModified() {
        return history.currentState() != savedState;
    }

    /** Markiert den aktuellen Stand als gespeichert. */
    void markSaved() {
        savedState = history.currentState();
    }

    // --- Rückgängig / Wiederholen -----------------------------------------

    public boolean canUndo() {
        return history.canUndo();
    }

    public int getMaxUndoSteps() {
        return history.getMaxSteps();
    }

    /** Ändert die maximale Anzahl Rückgängig-Schritte; überzählige älteste werden verworfen. */
    public void setMaxUndoSteps(int maxSteps) {
        history.setMaxSteps(maxSteps);
    }

    public boolean canRedo() {
        return history.canRedo();
    }

    /** Beschreibung der Änderung, die {@link #undo()} zurücknehmen würde, oder {@code null}. */
    public String getUndoDescription() {
        return history.undoDescription();
    }

    /** Beschreibung der Änderung, die {@link #redo()} wiederholen würde, oder {@code null}. */
    public String getRedoDescription() {
        return history.redoDescription();
    }

    /** Nimmt die letzte Änderung zurück. @return die bearbeitete Person, oder {@code null} */
    public Person undo() {
        EditHistory.Change change = history.undo();
        if (change.dataBefore() != null) {
            chronikData.restoreFrom(change.dataBefore());
        }
        reload(change.affected());
        return change.person();
    }

    /** Wiederholt die zuletzt zurückgenommene Änderung. @return die bearbeitete Person, oder {@code null} */
    public Person redo() {
        EditHistory.Change change = history.redo();
        if (change.dataAfter() != null) {
            chronikData.restoreFrom(change.dataAfter());
        }
        reload(change.affected());
        return change.person();
    }

    // --- Bilder -------------------------------------------------------------

    /** Zusatzangaben der Chronik (Bilder mit Markierungen). Nur über {@link #editImages} ändern. */
    public ChronikData getChronikData() {
        return chronikData;
    }

    /**
     * Ändert Bilder bzw. Markierungen als ein Rückgängig-Schritt.
     *
     * @param description Beschreibung für das Menü, z. B. „Markierung entfernen“
     * @return {@code false}, wenn sich nichts geändert hat
     */
    public boolean editImages(String description, Consumer<ChronikData> edit) {
        ChronikData before = chronikData.copy();
        edit.accept(chronikData);
        if (chronikData.equals(before)) {
            return false;
        }
        history.record(new EditHistory.Change(history.nextId(), description, List.of(), null, List.of(),
                before, chronikData.copy()));
        return true;
    }

    private void reload(List<Person> affected) {
        affected.forEach(p -> p.load(resolveNotes(p.getNode())));
        relink();
    }

    /** Knoten, die eine Bearbeitung der Person verändern kann: die Person und verknüpfte Notizen. */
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

    // --- Konflikte ------------------------------------------------------------

    /**
     * Konflikte, die durch {@code data} neu entstehen würden: „keine Kinder/Geschwister“
     * wird neu gesetzt, obwohl solche eingetragen sind. Bereits vorher gesetzte Angaben
     * werden nicht erneut gemeldet.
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

    /** Alle Personen, die an einem Konflikt beteiligt sind. */
    public List<Person> getPersonsWithConflicts() {
        return persons.values().stream().filter(Person::hasConflict).toList();
    }

    // --- Personen bearbeiten ---------------------------------------------------

    /**
     * Schreibt die Angaben in die GEDCOM-Daten der Person und liest sie neu ein.
     * Widersprüche bleiben dabei bestehen (siehe {@link Conflict.Resolution#KEEP_BOTH}).
     *
     * @return {@code false}, wenn sich nichts geändert hat (dann bleibt alles unverändert)
     */
    public boolean updatePerson(Person person, PersonData data) {
        return updatePerson(person, data, Set.of());
    }

    /**
     * Wie {@link #updatePerson(Person, PersonData)}; zusätzlich werden für die angegebenen
     * Konfliktarten die widersprechenden Verknüpfungen entfernt
     * ({@link Conflict.Resolution#FLAG_IS_RIGHT}):
     * <ul>
     *   <li>{@code NO_CHILDREN}: die Kinder werden aus den Familien der Person entfernt
     *       (damit auch beim Partner).</li>
     *   <li>{@code NO_SIBLINGS}: die Geschwister werden aus der Familie der Eltern entfernt.</li>
     * </ul>
     * Alles zusammen ist ein einziger Rückgängig-Schritt.
     */
    public boolean updatePerson(Person person, PersonData data, Set<Conflict.Type> removeConflictingLinks) {
        return updatePerson(person, data, removeConflictingLinks, null);
    }

    /**
     * Wie {@link #updatePerson(Person, PersonData, Set)}; zusätzlich werden im selben
     * Rückgängig-Schritt die Bilder geändert (z. B. neue Bilder der Person hinzugefügt).
     *
     * @param imageEdit Änderung an den Bildern, oder {@code null}
     */
    public boolean updatePerson(Person person, PersonData data, Set<Conflict.Type> removeConflictingLinks,
                                Consumer<ChronikData> imageEdit) {
        if (PersonData.of(person).equals(data) && removeConflictingLinks.isEmpty() && imageEdit == null) {
            return false;
        }
        ChronikData dataBefore = imageEdit != null ? chronikData.copy() : null;
        List<LinkRemoval> removals = linkRemovals(person, removeConflictingLinks);

        List<GedcomNode> touched = nodesOf(person);
        List<Person> affected = new ArrayList<>(List.of(person));
        for (LinkRemoval r : removals) {
            addIfAbsent(touched, r.family().getNode());
            addIfAbsent(touched, r.child().getNode());
            addIfAbsent(affected, r.child());
        }
        List<GedcomNode> before = touched.stream().map(GedcomNode::deepCopy).toList();
        GedcomNode node = person.getNode();

        String given = trim(data.givenName());
        String surname = trim(data.surname());
        GedcomNode name = node.child("NAME").orElseGet(() -> node.insertChild(0, "NAME", ""));
        name.setValue(surname.isEmpty() ? given : (given + " /" + surname + "/").trim());
        name.setChildValue("GIVN", given);
        name.setChildValue("SURN", surname);

        node.setChildValue("SEX", data.sex().toGedcom());
        updateEvent(node, "BIRT", data.birthDate(), data.birthPlace(), false);
        if (data.deceased()) {
            updateEvent(node, "DEAT", data.deathDate(), data.deathPlace(), true);
        } else {
            node.child("DEAT").ifPresent(node::removeChild);
        }
        node.setChildValue("OCCU", data.occupation());
        updateNotes(person, data.notes());

        if (data.noChildren()) {
            node.setChildValue("NCHI", "0");
        } else {
            node.child("NCHI").filter(n -> n.getValue().trim().equals("0")).ifPresent(node::removeChild);
        }
        if (data.noSiblings()) {
            node.setChildValue(Person.NO_SIBLINGS_TAG, "Y");
        } else {
            node.child(Person.NO_SIBLINGS_TAG).ifPresent(node::removeChild);
        }

        for (LinkRemoval r : removals) {
            removeLink(r.family().getNode(), "CHIL", r.child().getId());
            removeLink(r.child().getNode(), "FAMC", r.family().getId());
        }
        if (imageEdit != null) {
            imageEdit.accept(chronikData);
        }

        reload(affected);

        List<EditHistory.NodeChange> changes = new ArrayList<>();
        for (int i = 0; i < touched.size(); i++) {
            changes.add(new EditHistory.NodeChange(touched.get(i), before.get(i), touched.get(i).deepCopy()));
        }
        history.record(new EditHistory.Change(history.nextId(),
                "„" + person.getFullName() + "“ bearbeiten", changes, person, List.copyOf(affected),
                dataBefore, dataBefore != null ? chronikData.copy() : null));
        return true;
    }

    /** Ein Kind, das aus einer Familie entfernt werden soll. */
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

    private static <T> void addIfAbsent(List<T> list, T item) {
        if (!list.contains(item)) {
            list.add(item);
        }
    }

    /**
     * @param keepIfEmpty Ereignis auch ohne Datum und Ort behalten (GEDCOM: {@code 1 DEAT Y})
     */
    private static void updateEvent(GedcomNode node, String tag, String date, String place, boolean keepIfEmpty) {
        boolean empty = isBlank(date) && isBlank(place);
        GedcomNode event = node.child(tag).orElse(null);
        if (event == null) {
            if (empty && !keepIfEmpty) {
                return;
            }
            event = node.addChild(tag, "");
        }
        event.setChildValue("DATE", date);
        event.setChildValue("PLAC", place);
        if (event.getChildren().isEmpty()) {
            if (keepIfEmpty) {
                event.setValue("Y");
            } else {
                node.removeChild(event);
            }
        } else {
            event.setValue("");
        }
    }

    private static void updateNotes(Person person, List<String> texts) {
        GedcomNode node = person.getNode();
        List<Note> existing = person.getNoteEntries();
        for (int i = 0; i < Math.max(existing.size(), texts.size()); i++) {
            String text = i < texts.size() ? trim(texts.get(i)) : "";
            if (i < existing.size()) {
                Note note = existing.get(i);
                if (text.isEmpty()) {
                    node.removeChild(note.reference());
                } else {
                    note.text().setValue(text);
                }
            } else if (!text.isEmpty()) {
                node.addChild("NOTE", text);
            }
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** Alle Datensätze der Datei in Originalreihenfolge. */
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

    public Family getFamily(String id) {
        return families.get(id);
    }
}
