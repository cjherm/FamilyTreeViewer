package de.familytreeviewer.model;

import java.util.List;

/**
 * Widerspruch zwischen einer „bekannt: keine“-Angabe einer Person und vorhandenen Einträgen.
 *
 * @param type   welche Angabe betroffen ist
 * @param person die Person mit der Angabe
 * @param others die widersprechenden Einträge: bei {@link Type#NO_CHILDREN} die eingetragenen
 *               Kinder, bei {@link Type#NO_SIBLINGS} die eingetragenen Geschwister
 */
public record Conflict(Type type, Person person, List<Person> others) {

    public enum Type {
        /** „Keine Kinder“, aber Kinder sind eingetragen. */
        NO_CHILDREN,
        /** „Keine Geschwister“, aber die Eltern haben weitere Kinder. */
        NO_SIBLINGS
    }

    public Conflict {
        others = List.copyOf(others);
    }

    /** Wie ein Konflikt beim Speichern aufgelöst wird. */
    public enum Resolution {
        /** Die „keine“-Angabe stimmt: widersprechende Verknüpfungen werden entfernt. */
        FLAG_IS_RIGHT,
        /** Die vorhandenen Einträge stimmen: die „keine“-Angabe wird nicht gesetzt. */
        ENTRIES_ARE_RIGHT,
        /** Beides bleibt; der Konflikt wird angezeigt. */
        KEEP_BOTH
    }
}
