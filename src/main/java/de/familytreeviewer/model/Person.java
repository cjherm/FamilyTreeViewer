package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Person {

    private static final Pattern YEAR = Pattern.compile("(\\d{3,4})(?!.*\\d{3,4})");

    private final GedcomNode node;
    private final String id;
    private String givenName;
    private String surname;
    private String birthSurname;
    private Sex sex;
    private Event birth;
    private Event baptism;
    private Event firstCommunion;
    private Event confirmation;
    private List<Activity> education;
    private List<Activity> occupations;
    private Event death;
    private String occupation;
    private MonthDay nameDay;
    private List<Note> notes;
    private boolean noChildren;
    private boolean noSiblings;

    /** GEDCOM-Tag für „keine Geschwister“ (kein Standard-Tag vorhanden, daher eigenes). */
    static final String NO_SIBLINGS_TAG = "_NOSIBLINGS";
    /** Eigenes Feld für den Namenstag, z. B. {@code 1 _NAMEDAY 29 JUN}. */
    static final String NAME_DAY_TAG = "_NAMEDAY";
    /** Taufe: {@code BAPM} (Standard für neue Einträge) oder {@code CHR} aus anderen Programmen. */
    static final String BAPTISM_TAG = "BAPM";
    static final String CHRISTENING_TAG = "CHR";
    static final String FIRST_COMMUNION_TAG = "FCOM";
    static final String CONFIRMATION_TAG = "CONF";

    private final List<Family> parentFamilies = new ArrayList<>();
    private final List<Family> spouseFamilies = new ArrayList<>();

    Person(GedcomNode node, List<Note> notes) {
        this.node = node;
        this.id = node.getXref();
        load(notes);
    }

    /** Liest alle Angaben (erneut) aus dem GEDCOM-Knoten. */
    void load(List<Note> notes) {
        this.notes = List.copyOf(notes);

        GedcomNode name = node.child("NAME").orElse(null);
        String raw = name == null ? "" : name.getValue();
        String given = name == null ? null : name.childValue("GIVN");
        String sur = name == null ? null : name.childValue("SURN");

        int slash = raw.indexOf('/');
        if (given == null) {
            given = (slash >= 0 ? raw.substring(0, slash) : raw).trim();
        }
        if (sur == null) {
            sur = surnameOf(raw);
        }
        this.givenName = given;
        this.surname = sur == null ? "" : sur;
        GedcomNode birthName = birthNameNode(node);
        String birthSur = null;
        if (birthName != null) {
            birthSur = birthName.childValue("SURN");
            if (birthSur == null) {
                birthSur = surnameOf(birthName.getValue());
            }
        }
        this.birthSurname = birthSur == null || birthSur.isBlank() ? null : birthSur.trim();

        this.sex = Sex.fromGedcom(node.childValue("SEX"));
        this.birth = Event.from(node.child("BIRT").orElse(null));
        this.death = Event.from(node.child("DEAT").orElse(null));
        this.baptism = Event.from(baptismNode(node));
        this.firstCommunion = Event.from(node.child(FIRST_COMMUNION_TAG).orElse(null));
        this.confirmation = Event.from(node.child(CONFIRMATION_TAG).orElse(null));
        this.education = node.children(Activity.EDUCATION_TAG).stream().map(Activity::from).toList();
        this.occupations = node.children(Activity.OCCUPATION_TAG).stream().map(Activity::from).toList();
        this.occupation = occupations.stream().map(Activity::name).filter(Objects::nonNull).findFirst().orElse(null);
        this.nameDay = GedcomDate.parseDayMonth(node.childValue(NAME_DAY_TAG));
        // GEDCOM-Standard: Anzahl der Kinder (NCHI) = 0
        this.noChildren = "0".equals(node.childValue("NCHI"));
        this.noSiblings = node.child(NO_SIBLINGS_TAG).isPresent();
    }

    public GedcomNode getNode() {
        return node;
    }

    public String getId() {
        return id;
    }

    public String getGivenName() {
        return givenName;
    }

    public String getSurname() {
        return surname;
    }

    public String getFullName() {
        String full = (givenName + " " + surname).trim();
        return full.isEmpty() ? "(ohne Namen)" : full;
    }

    /** Geburtsname, wenn er sich vom Nachnamen unterscheidet (z. B. nach der Heirat), sonst {@code null}. */
    public String getBirthSurname() {
        return birthSurname == null || birthSurname.equals(surname) ? null : birthSurname;
    }

    public Sex getSex() {
        return sex;
    }

    public Event getBirth() {
        return birth;
    }

    public Event getDeath() {
        return death;
    }

    /** Taufe ({@code BAPM}, sonst {@code CHR}), oder {@code null}. */
    public Event getBaptism() {
        return baptism;
    }

    public Event getFirstCommunion() {
        return firstCommunion;
    }

    public Event getConfirmation() {
        return confirmation;
    }

    /** Bildungsabschnitte in der Reihenfolge der Datei. */
    public List<Activity> getEducation() {
        return education;
    }

    /** Berufe in der Reihenfolge der Datei. */
    public List<Activity> getOccupations() {
        return occupations;
    }

    /** {@code true}, wenn ein Sterbeereignis vorhanden ist (auch ohne Datum). */
    public boolean isDeceased() {
        return death != null;
    }

    /** Der vom Nutzer gewählte Namenstag, oder {@code null}. */
    public MonthDay getNameDay() {
        return nameDay;
    }

    /** Erste Berufsbezeichnung, oder {@code null}. */
    public String getOccupation() {
        return occupation;
    }

    public List<String> getNotes() {
        return notes.stream().map(n -> n.text().getValue()).toList();
    }

    List<Note> getNoteEntries() {
        return notes;
    }

    /** Familien, in denen die Person Kind ist. */
    public List<Family> getParentFamilies() {
        return Collections.unmodifiableList(parentFamilies);
    }

    /** Familien, in denen die Person Ehepartner bzw. Elternteil ist. */
    public List<Family> getSpouseFamilies() {
        return Collections.unmodifiableList(spouseFamilies);
    }

    /** Vater aus der ersten Elternfamilie, in der einer erfasst ist, oder {@code null}. */
    public Person getFather() {
        return parentFamilies.stream().map(Family::getHusband)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** Mutter aus der ersten Elternfamilie, in der eine erfasst ist, oder {@code null}. */
    public Person getMother() {
        return parentFamilies.stream().map(Family::getWife)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** Alle Kinder aus allen Partnerschaften, ohne Doppelte. */
    public List<Person> getChildren() {
        return spouseFamilies.stream().flatMap(f -> f.getChildren().stream()).distinct().toList();
    }

    /**
     * Erstgeborenes Kind (siehe {@link #sortByBirth(List)}), oder {@code null},
     * wenn es keine Kinder gibt.
     */
    public Person getEldestChild() {
        List<Person> children = sortByBirth(getChildren());
        return children.isEmpty() ? null : children.get(0);
    }

    /**
     * Alle Kinder der Elternfamilien in Geburtsreihenfolge, einschließlich dieser Person.
     * Leer, wenn keine Eltern erfasst sind.
     */
    public List<Person> getSiblingsInBirthOrder() {
        return sortByBirth(parentFamilies.stream()
                .flatMap(f -> f.getChildren().stream()).distinct().toList());
    }

    /** Nächstälteres Geschwister, oder {@code null}. */
    public Person getOlderSibling() {
        List<Person> siblings = getSiblingsInBirthOrder();
        int index = siblings.indexOf(this);
        return index > 0 ? siblings.get(index - 1) : null;
    }

    /** Nächstjüngeres Geschwister, oder {@code null}. */
    public Person getYoungerSibling() {
        List<Person> siblings = getSiblingsInBirthOrder();
        int index = siblings.indexOf(this);
        return index >= 0 && index < siblings.size() - 1 ? siblings.get(index + 1) : null;
    }

    /**
     * Sortiert nach Geburtsdatum. Personen ohne lesbares Geburtsdatum kommen ans Ende;
     * untereinander (und bei gleichem Datum) bleibt die Reihenfolge der Datei erhalten.
     */
    public static List<Person> sortByBirth(List<Person> persons) {
        return persons.stream()
                .sorted(Comparator.comparing(Person::getBirthSortKey,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** Sortierschlüssel des Geburtsdatums (JJJJMMTT), oder {@code null}. */
    public Integer getBirthSortKey() {
        return birth == null ? null : GedcomDate.sortKey(birth.date());
    }

    // --- „Bekannt: keine“ und Konflikte -------------------------------------

    /** Bekannt, dass die Person keine Kinder hat. */
    public boolean hasNoChildrenFlag() {
        return noChildren;
    }

    /** Bekannt, dass die Person keine Geschwister hat. */
    public boolean hasNoSiblingsFlag() {
        return noSiblings;
    }

    /** Geschwister ohne die Person selbst, in Geburtsreihenfolge. */
    public List<Person> getSiblings() {
        List<Person> siblings = new ArrayList<>(getSiblingsInBirthOrder());
        siblings.remove(this);
        return siblings;
    }

    /** Eingetragene Kinder, die „Keine Kinder“ widersprechen (leer, wenn kein Konflikt). */
    public List<Person> getNoChildrenConflicts() {
        return noChildren ? getChildren() : List.of();
    }

    /**
     * Eltern, deren weitere Kinder „Keine Geschwister“ widersprechen
     * (leer, wenn kein Konflikt).
     */
    public List<Person> getNoSiblingsConflicts() {
        if (!noSiblings) {
            return List.of();
        }
        return parentFamilies.stream()
                .filter(f -> f.getChildren().size() > 1)
                .flatMap(f -> java.util.stream.Stream.of(f.getHusband(), f.getWife()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /** {@code true}, wenn die Person an irgendeinem Konflikt beteiligt ist. */
    public boolean hasConflict() {
        if (!getNoChildrenConflicts().isEmpty() || !getNoSiblingsConflicts().isEmpty()) {
            return true;
        }
        // Gegenseite: ein Elternteil sagt „keine Kinder“ ...
        if (parentFamilies.stream().flatMap(f -> java.util.stream.Stream.of(f.getHusband(), f.getWife()))
                .anyMatch(p -> p != null && p.hasNoChildrenFlag())) {
            return true;
        }
        // ... oder ein eigenes Kind sagt „keine Geschwister“, hat aber welche.
        return spouseFamilies.stream().anyMatch(Family::hasNoSiblingsConflict);
    }

    void clearFamilies() {
        parentFamilies.clear();
        spouseFamilies.clear();
    }

    void addParentFamily(Family family) {
        parentFamilies.add(family);
    }

    void addSpouseFamily(Family family) {
        spouseFamilies.add(family);
    }

    /** Geburtsjahr, falls aus dem Datum ablesbar. */
    public String getBirthYear() {
        return year(birth);
    }

    /** Sterbejahr, falls aus dem Datum ablesbar. */
    public String getDeathYear() {
        return year(death);
    }

    private static String year(Event event) {
        if (event == null || event.date() == null) {
            return null;
        }
        Matcher m = YEAR.matcher(event.date());
        return m.find() ? m.group(1) : null;
    }

    /** Nachname zwischen den Schrägstrichen, z. B. {@code Anna /Schmidt/} → „Schmidt“, sonst {@code null}. */
    static String surnameOf(String rawName) {
        int slash = rawName == null ? -1 : rawName.indexOf('/');
        if (slash < 0) {
            return null;
        }
        int end = rawName.indexOf('/', slash + 1);
        return (end > slash ? rawName.substring(slash + 1, end) : rawName.substring(slash + 1)).trim();
    }

    /** Weiterer {@code NAME} mit {@code TYPE birth} (oder {@code maiden}), oder {@code null}. */
    static GedcomNode birthNameNode(GedcomNode person) {
        List<GedcomNode> names = person.children("NAME");
        for (int i = 1; i < names.size(); i++) {
            String type = names.get(i).childValue("TYPE");
            if (type != null && (type.equalsIgnoreCase("birth") || type.equalsIgnoreCase("maiden"))) {
                return names.get(i);
            }
        }
        return null;
    }

    /** Die Taufe: {@code BAPM}, oder {@code CHR}, wenn nur das vorhanden ist. */
    static GedcomNode baptismNode(GedcomNode person) {
        return person.child(BAPTISM_TAG).or(() -> person.child(CHRISTENING_TAG)).orElse(null);
    }

    @Override
    public String toString() {
        return getFullName();
    }
}
