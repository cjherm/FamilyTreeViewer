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
        Map<String, GedcomNode> noteRecords = new HashMap<>();
        for (GedcomNode record : records) {
            if (record.getTag().equals("NOTE") && record.getXref() != null) {
                noteRecords.put(record.getXref(), record);
            }
        }

        for (GedcomNode record : records) {
            if (record.getTag().equals("INDI") && record.getXref() != null) {
                persons.put(record.getXref(), new Person(record, resolveNotes(record, noteRecords)));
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

    private static List<String> resolveNotes(GedcomNode record, Map<String, GedcomNode> noteRecords) {
        List<String> notes = new ArrayList<>();
        for (GedcomNode note : record.children("NOTE")) {
            GedcomNode referenced = noteRecords.get(note.getValue());
            String text = referenced != null ? referenced.getValue() : note.getValue();
            if (!text.isBlank()) {
                notes.add(text);
            }
        }
        return notes;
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
