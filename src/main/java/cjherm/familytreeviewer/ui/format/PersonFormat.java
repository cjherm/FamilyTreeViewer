package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.Age;
import cjherm.familytreeviewer.model.Anniversary;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Sex;
import cjherm.familytreeviewer.texts.Texts;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Uniform text representation of persons in the UI. */
public final class PersonFormat {

    private PersonFormat() {
    }

    /** Given name and surname, or a placeholder for a person without a name. */
    public static String fullName(Person person) {
        String name = person.getFullName();
        return name.isEmpty() ? Texts.get("person.noName") : name;
    }

    /** The first given name ("Anna" for "Anna Maria"); the full name if there is none. */
    public static String firstName(Person person) {
        String given = person.getGivenName().trim();
        return given.isEmpty() ? fullName(person) : given.split("\\s+")[0];
    }

    /**
     * Age as text (English examples): living e.g. "76 years", "74–75 years", "about 75 years", "at least 75 years";
     * deceased "Died at the age of 75 years" (or "died …" in the middle of a sentence).
     */
    public static String age(Age age, boolean sentenceStart) {
        String years = switch (age.kind()) {
            case EXACT -> years(age.min());
            case RANGE -> Texts.get("age.range", age.min(), age.max());
            case APPROX -> Texts.get("age.approx", years(age.estimate()));
            case AT_LEAST -> Texts.get("age.atLeast", years(age.min()));
            case AT_MOST -> Texts.get("age.atMost", years(age.max()));
        };
        if (!age.deceased()) {
            return age.kind() == Age.Kind.EXACT && age.min() == 0 ? Texts.get("age.underOne") : years;
        }
        String text = age.kind() == Age.Kind.EXACT && age.min() == 0
                ? Texts.get("age.diedFirstYear")
                : Texts.get("age.deceased", years);
        return sentenceStart ? Character.toUpperCase(text.charAt(0)) + text.substring(1) : text;
    }

    /**
     * "Birthday today!", "Birthday tomorrow!" or "Birthday in 5 days!";
     * for deceased persons "Would have had a birthday today" or "… tomorrow".
     */
    public static String birthday(int daysUntil, boolean deceased) {
        if (deceased) {
            return Texts.get(daysUntil == 0 ? "birthday.deceasedToday" : "birthday.deceasedTomorrow");
        }
        return switch (daysUntil) {
            case 0 -> Texts.get("birthday.today");
            case 1 -> Texts.get("birthday.tomorrow");
            default -> Texts.get("birthday.inDays", daysUntil);
        };
    }

    /** Given name and initial of the surname, e.g. "Peter M.". */
    static String shortName(Person person) {
        String given = person.getGivenName().trim();
        String surname = person.getSurname().trim();
        if (surname.isEmpty()) {
            return given.isEmpty() ? fullName(person) : given;
        }
        if (given.isEmpty()) {
            return surname;
        }
        return given + " " + surname.charAt(0) + ".";
    }

    /** Calendar entry, e.g. "Peter M. (turns 23)", "† Heinrich M. (…)", "Peter M. (name day)" (wording from the texts). */
    public static String anniversary(Anniversary a) {
        String name = shortName(a.person());
        return switch (a.type()) {
            case BIRTH -> Texts.get("anniversary.birth", name, a.count());
            case DEATH -> Texts.get("anniversary.death", name, a.count());
            case NAME_DAY -> Texts.get("anniversary.nameDay", name);
        };
    }

    /** Like {@link #anniversary} where space is scarce (printed calendar): "* Peter M. (23)", "† Heinrich M. (31)". */
    public static String anniversaryShort(Anniversary a) {
        return switch (a.type()) {
            case BIRTH -> "* " + shortName(a.person()) + " (" + a.count() + ")";
            case DEATH -> "† " + shortName(a.person()) + " (" + a.count() + ")";
            case NAME_DAY -> anniversary(a);
        };
    }

    /** One or two names: "Heinrich and Anna Müller", with different surnames "Heinrich Müller and Anna Schmidt". */
    static String couple(List<Person> persons) {
        Person first = persons.get(0);
        if (persons.size() == 1) {
            return fullName(first);
        }
        Person second = persons.get(1);
        boolean sameSurname = !first.getSurname().isBlank() && first.getSurname().equals(second.getSurname())
                && !first.getGivenName().isBlank() && !second.getGivenName().isBlank();
        return Texts.get("onThisDay.couple", sameSurname ? first.getGivenName() : fullName(first),
                fullName(second));
    }

    /**
     * Birth name, years and age in one line, e.g. "née Müller, 1923–2008, died at the age of 84" or
     * "* 1976, 50 years old"; empty if nothing is known.
     */
    public static String subtitle(Person person, LocalDate today) {
        List<String> parts = new ArrayList<>();
        if (person.getBirthSurname() != null) {
            parts.add(Texts.get("person.bornAs", person.getBirthSurname()));
        }
        String span = lifespan(person);
        if (!span.isEmpty()) {
            parts.add(span);
        }
        Age.of(person, today).ifPresent(age -> {
            String text = age(age, parts.isEmpty());
            parts.add(age.deceased() ? text : Texts.get("age.living", text));
        });
        return String.join(", ", parts);
    }

    /** Date and place of an event, e.g. "3 April 1920 in Stuttgart"; empty if nothing is recorded. */
    public static String event(Event event) {
        if (event == null || event.isEmpty()) {
            return "";
        }
        String date = GedcomDateFormatter.format(event.date());
        if (event.place() == null || event.place().isBlank()) {
            return date;
        }
        return date.isEmpty() ? Texts.get("place.in", event.place()) : Texts.get("place.dateIn", date, event.place());
    }

    private static String years(int n) {
        return Texts.count("age.years", n);
    }

    /** E.g. "1920–1995", "* 1948", "† 2019" or empty. */
    public static String lifespan(Person person) {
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

    /** E.g. "Heinrich Müller (1920–1995)". */
    public static String nameWithLifespan(Person person) {
        String span = lifespan(person);
        return span.isEmpty() ? fullName(person) : fullName(person) + " (" + span + ")";
    }

    /** E.g. "Müller, Heinrich (1920–1995)", for sorted lists. */
    public static String listEntry(Person person) {
        String name;
        if (person.getSurname().isEmpty()) {
            name = fullName(person);
        } else if (person.getGivenName().isEmpty()) {
            name = person.getSurname();
        } else {
            name = person.getSurname() + ", " + person.getGivenName();
        }
        if (person.getBirthSurname() != null) {
            name = Texts.get("person.withBirthName", name, person.getBirthSurname());
        }
        String span = lifespan(person);
        return span.isEmpty() ? name : name + " (" + span + ")";
    }

    public static String sex(Sex sex) {
        return switch (sex) {
            case MALE -> Texts.get("sex.male");
            case FEMALE -> Texts.get("sex.female");
            case UNKNOWN -> Texts.get("sex.unknown");
        };
    }

    /** Name of the person with this identifier; also for identifiers without a person (e.g. deleted). */
    public static String name(FamilyTree tree, String personId) {
        Person person = tree.getPerson(personId);
        return person != null ? fullName(person) : Texts.get("person.unknown", personId);
    }

    /** Search in person lists: name or list entry contains the search text (ignoring case). */
    public static boolean matches(Person person, String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        return q.isEmpty()
                || listEntry(person).toLowerCase(Locale.ROOT).contains(q)
                || fullName(person).toLowerCase(Locale.ROOT).contains(q)
                || (person.getBirthSurname() != null
                        && (person.getGivenName() + " " + person.getBirthSurname()).toLowerCase(Locale.ROOT).contains(q));
    }
}
