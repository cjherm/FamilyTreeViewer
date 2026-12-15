package de.familytreeviewer.ui;

import de.familytreeviewer.model.Age;
import de.familytreeviewer.model.Anniversary;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import de.familytreeviewer.model.Sex;

import java.util.Locale;

/** Einheitliche Textdarstellung von Personen in der Oberfläche. */
final class PersonFormat {

    private PersonFormat() {
    }

    /**
     * Alter als Text: lebend z. B. „76 Jahre“, „74–75 Jahre“, „ca. 75 Jahre“, „mindestens 75 Jahre“;
     * verstorben „Wurde 75 Jahre alt“ (bzw. „wurde …“ mitten im Satz).
     */
    static String age(Age age, boolean sentenceStart) {
        String years = switch (age.kind()) {
            case EXACT -> years(age.min());
            case RANGE -> age.min() + "–" + age.max() + " Jahre";
            case APPROX -> "ca. " + years(age.estimate());
            case AT_LEAST -> "mindestens " + years(age.min());
            case AT_MOST -> "höchstens " + years(age.max());
        };
        if (!age.deceased()) {
            return age.kind() == Age.Kind.EXACT && age.min() == 0 ? "unter 1 Jahr" : years;
        }
        String text = age.kind() == Age.Kind.EXACT && age.min() == 0
                ? "starb im ersten Lebensjahr"
                : "wurde " + years + " alt";
        return sentenceStart ? Character.toUpperCase(text.charAt(0)) + text.substring(1) : text;
    }

    /**
     * „Hat heute Geburtstag!“, „Hat morgen Geburtstag!“ oder „Hat in 5 Tagen Geburtstag!“;
     * bei Verstorbenen „Hätte heute Geburtstag“ bzw. „Hätte morgen Geburtstag“.
     */
    static String birthday(int daysUntil, boolean deceased) {
        if (deceased) {
            return daysUntil == 0 ? "Hätte heute Geburtstag" : "Hätte morgen Geburtstag";
        }
        return switch (daysUntil) {
            case 0 -> "Hat heute Geburtstag!";
            case 1 -> "Hat morgen Geburtstag!";
            default -> "Hat in " + daysUntil + " Tagen Geburtstag!";
        };
    }

    /** Vorname und Initial des Nachnamens, z. B. „Peter M.“. */
    static String shortName(Person person) {
        String given = person.getGivenName().trim();
        String surname = person.getSurname().trim();
        if (surname.isEmpty()) {
            return given.isEmpty() ? person.getFullName() : given;
        }
        if (given.isEmpty()) {
            return surname;
        }
        return given + " " + surname.charAt(0) + ".";
    }

    /** Kalendereintrag, z. B. „Peter M. (23ter)“, „† Heinrich M. (31ter Todestag)“, „Peter M. (Namenstag)“. */
    static String anniversary(Anniversary a) {
        String name = shortName(a.person());
        return switch (a.type()) {
            case BIRTH -> name + " (" + a.count() + "ter)";
            case DEATH -> "† " + name + " (" + a.count() + "ter Todestag)";
            case NAME_DAY -> name + " (Namenstag)";
        };
    }

    private static String years(int n) {
        return n == 1 ? "1 Jahr" : n + " Jahre";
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
        if (person.getBirthSurname() != null) {
            name += " geb. " + person.getBirthSurname();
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
                || person.getFullName().toLowerCase(Locale.ROOT).contains(q)
                || (person.getBirthSurname() != null
                        && (person.getGivenName() + " " + person.getBirthSurname()).toLowerCase(Locale.ROOT).contains(q));
    }
}
