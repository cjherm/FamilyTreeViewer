package de.familytreeviewer.ui;

import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import de.familytreeviewer.model.Sex;

import java.util.Locale;

/** Einheitliche Textdarstellung von Personen in der Oberfläche. */
final class PersonFormat {

    private PersonFormat() {
    }

    /** z. B. „1920–1995“, „* 1948“, „† 2019“ oder leer. */
    static String lifespan(Person person) {
        String birth = person.getBirthYear();
        String death = person.getDeathYear();
        if (birth != null && death != null) {
            return birth + "–" + death;
        }
        if (birth != null) {
            return person.isDeceased() ? birth + "–?" : "* " + birth;
        }
        if (death != null) {
            return "† " + death;
        }
        return "";
    }

    /** z. B. „Heinrich Müller (1920–1995)“. */
    static String nameWithLifespan(Person person) {
        String span = lifespan(person);
        return span.isEmpty() ? person.getFullName() : person.getFullName() + " (" + span + ")";
    }

    /** z. B. „Müller, Heinrich (1920–1995)“ – für sortierte Listen. */
    static String listEntry(Person person) {
        String name;
        if (person.getSurname().isEmpty()) {
            name = person.getFullName();
        } else if (person.getGivenName().isEmpty()) {
            name = person.getSurname();
        } else {
            name = person.getSurname() + ", " + person.getGivenName();
        }
        String span = lifespan(person);
        return span.isEmpty() ? name : name + " (" + span + ")";
    }

    static String sex(Sex sex) {
        return switch (sex) {
            case MALE -> "männlich";
            case FEMALE -> "weiblich";
            case UNKNOWN -> "unbekannt";
        };
    }

    /** Name der Person mit dieser Kennung; auch für Kennungen ohne Person (z. B. gelöscht). */
    static String name(FamilyTree tree, String personId) {
        Person person = tree.getPerson(personId);
        return person != null ? person.getFullName() : "Unbekannte Person (" + personId + ")";
    }

    /** Suche in Personenlisten: Name oder Listeneintrag enthält den Suchtext (ohne Groß/klein). */
    static boolean matches(Person person, String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        return q.isEmpty()
                || listEntry(person).toLowerCase(Locale.ROOT).contains(q)
                || person.getFullName().toLowerCase(Locale.ROOT).contains(q);
    }
}
