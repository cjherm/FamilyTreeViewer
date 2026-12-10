package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

import java.util.List;
import java.util.Objects;

/**
 * Schreibt die Angaben aus {@link PersonData} in den GEDCOM-Datensatz einer Person.
 * Angaben, die die Anwendung nicht kennt, bleiben unverändert erhalten.
 */
final class PersonWriter {

    private PersonWriter() {
    }

    /** Überträgt alle Angaben; die Person muss danach neu eingelesen werden. */
    static void write(Person person, PersonData data) {
        GedcomNode node = person.getNode();

        String given = trim(data.givenName());
        String surname = trim(data.surname());
        GedcomNode name = node.child("NAME").orElseGet(() -> node.insertChild(0, "NAME", ""));
        name.setValue(surname.isEmpty() ? given : (given + " /" + surname + "/").trim());
        name.setChildValue("GIVN", given);
        name.setChildValue("SURN", surname);

        node.setChildValue("SEX", data.sex().toGedcom());
        writeEvent(node, "BIRT", data.birthDate(), data.birthPlace(), false);
        if (data.deceased()) {
            writeEvent(node, "DEAT", data.deathDate(), data.deathPlace(), true);
        } else {
            node.child("DEAT").ifPresent(node::removeChild);
        }
        node.setChildValue("OCCU", data.occupation());
        writeNotes(person, data.notes());

        if (data.noChildren()) {
            node.setChildValue("NCHI", "0");
        } else {
            node.child("NCHI").filter(n -> n.getValue().trim().equals("0")).ifPresent(node::removeChild);
        }
        // Nur bei einer Änderung schreiben: ein unlesbarer Wert (z. B. aus einem anderen Programm)
        // bleibt sonst erhalten.
        if (!Objects.equals(data.nameDay(), person.getNameDay())) {
            if (data.nameDay() != null) {
                node.setChildValue(Person.NAME_DAY_TAG, GedcomDate.formatDayMonth(data.nameDay()));
            } else {
                node.child(Person.NAME_DAY_TAG).ifPresent(node::removeChild);
            }
        }
        if (data.noSiblings()) {
            node.setChildValue(Person.NO_SIBLINGS_TAG, "Y");
        } else {
            node.child(Person.NO_SIBLINGS_TAG).ifPresent(node::removeChild);
        }
    }

    /**
     * @param keepIfEmpty Ereignis auch ohne Datum und Ort behalten (GEDCOM: {@code 1 DEAT Y})
     */
    private static void writeEvent(GedcomNode node, String tag, String date, String place, boolean keepIfEmpty) {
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

    /**
     * Notizen der Reihe nach ersetzen; leere werden gelöscht, zusätzliche angehängt.
     * Verweise auf Notiz-Datensätze bleiben erhalten (deren Text wird geändert).
     */
    private static void writeNotes(Person person, List<String> texts) {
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
}
