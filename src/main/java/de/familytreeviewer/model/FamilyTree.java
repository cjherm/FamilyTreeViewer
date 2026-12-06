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

/**
 * Personen und Familien einer GEDCOM-Datei, untereinander verknüpft.
 */
public final class FamilyTree {

    private final List<GedcomNode> records;
    private final Map<String, Person> persons = new LinkedHashMap<>();
    private final Map<String, Family> families = new LinkedHashMap<>();
    private final Map<String, GedcomNode> noteRecords = new HashMap<>();
    private final EditHistory history = new EditHistory();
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
            if (!record.getTag().equals("FAM") || record.getXref() == null) {
                continue;
            }
            Family family = new Family(record);
            families.put(record.getXref(), family);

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

    /** Nimmt die letzte Änderung zurück. @return die betroffene Person */
    public Person undo() {
        EditHistory.Change change = history.undo();
        reload(change.person());
        return change.person();
    }

    /** Wiederholt die zuletzt zurückgenommene Änderung. @return die betroffene Person */
    public Person redo() {
        EditHistory.Change change = history.redo();
        reload(change.person());
        return change.person();
    }

    private void reload(Person person) {
        person.load(resolveNotes(person.getNode()));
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

    /**
     * Schreibt die Angaben in die GEDCOM-Daten der Person und liest sie neu ein.
     *
     * @return {@code false}, wenn sich nichts geändert hat (dann bleibt alles unverändert)
     */
    public boolean updatePerson(Person person, PersonData data) {
        if (PersonData.of(person).equals(data)) {
            return false;
        }
        List<GedcomNode> touched = nodesOf(person);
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

        person.load(resolveNotes(node));

        List<EditHistory.NodeChange> changes = new ArrayList<>();
        for (int i = 0; i < touched.size(); i++) {
            changes.add(new EditHistory.NodeChange(touched.get(i), before.get(i), touched.get(i).deepCopy()));
        }
        history.record(new EditHistory.Change(history.nextId(),
                "„" + person.getFullName() + "“ bearbeiten", changes, person));
        return true;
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
