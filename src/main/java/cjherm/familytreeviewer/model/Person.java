package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A person from the GEDCOM file ({@code INDI} record) with the data the program shows and edits: names, sex,
 * events, education and occupations, notes, name day, the "no children"/"no siblings" flags, and the links to the
 * families. The GEDCOM node is the single source of truth: the fields are read from it, edits are written into
 * it ({@link PersonWriter}) and read again.
 */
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
    private String lifeText;

    /** GEDCOM tag for "no siblings" (there is no standard tag, hence an own one). */
    public static final String NO_SIBLINGS_TAG = "_NOSIBLINGS";
    /** Own field for the name day, e.g. {@code 1 _NAMEDAY 29 JUN}. */
    public static final String NAME_DAY_TAG = "_NAMEDAY";
    /** Own field for the text about the life written by the user; missing while the text is made from the data. */
    public static final String LIFE_TEXT_TAG = "_FTV_LIFETEXT";
    /** Baptism: {@code BAPM} (default for new entries) or {@code CHR} from other programs. */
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

    /** Reads (again) all data from the GEDCOM node. */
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
        // GEDCOM standard: number of children (NCHI) = 0
        this.noChildren = "0".equals(node.childValue("NCHI"));
        this.noSiblings = node.child(NO_SIBLINGS_TAG).isPresent();
        String life = node.childValue(LIFE_TEXT_TAG);
        this.lifeText = life == null || life.isBlank() ? null : life.trim();
    }

    GedcomNode getNode() {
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

    /** Given name and surname; empty if the person has no name (the UI shows a placeholder then). */
    public String getFullName() {
        return (givenName + " " + surname).trim();
    }

    /** Birth name if it differs from the surname (e.g. after marriage), otherwise {@code null}. */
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

    /** Baptism ({@code BAPM}, otherwise {@code CHR}), or {@code null}. */
    public Event getBaptism() {
        return baptism;
    }

    public Event getFirstCommunion() {
        return firstCommunion;
    }

    public Event getConfirmation() {
        return confirmation;
    }

    /** Education stages in file order. */
    public List<Activity> getEducation() {
        return education;
    }

    /** Occupations in file order. */
    public List<Activity> getOccupations() {
        return occupations;
    }

    /** {@code true} if there is a death event (even without a date). */
    public boolean isDeceased() {
        return death != null;
    }

    /** The name day chosen by the user, or {@code null}. */
    public MonthDay getNameDay() {
        return nameDay;
    }

    /** The text about the life written by the user, or {@code null} while it is made from the data. */
    public String getLifeText() {
        return lifeText;
    }

    /** First job title, or {@code null}. */
    String getOccupation() {
        return occupation;
    }

    public List<String> getNotes() {
        return notes.stream().map(n -> n.text().getValue()).toList();
    }

    List<Note> getNoteEntries() {
        return notes;
    }

    /** Families in which the person is a child. */
    public List<Family> getParentFamilies() {
        return Collections.unmodifiableList(parentFamilies);
    }

    /** Families in which the person is a spouse or parent. */
    public List<Family> getSpouseFamilies() {
        return Collections.unmodifiableList(spouseFamilies);
    }

    /** Father from the first parent family that records one, or {@code null}. */
    public Person getFather() {
        return parentFamilies.stream().map(Family::getHusband)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** Mother from the first parent family that records one, or {@code null}. */
    public Person getMother() {
        return parentFamilies.stream().map(Family::getWife)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** All children from all partnerships, without duplicates. */
    public List<Person> getChildren() {
        return spouseFamilies.stream().flatMap(f -> f.getChildren().stream()).distinct().toList();
    }

    /**
     * First-born child (see {@link #sortByBirth(List)}), or {@code null} if there are no
     * children.
     */
    Person getEldestChild() {
        List<Person> children = sortByBirth(getChildren());
        return children.isEmpty() ? null : children.get(0);
    }

    /**
     * All children of the parent families in birth order, including this person.
     * Empty if no parents are recorded.
     */
    List<Person> getSiblingsInBirthOrder() {
        return sortByBirth(parentFamilies.stream()
                .flatMap(f -> f.getChildren().stream()).distinct().toList());
    }

    /** Next older sibling, or {@code null}. */
    public Person getOlderSibling() {
        List<Person> siblings = getSiblingsInBirthOrder();
        int index = siblings.indexOf(this);
        return index > 0 ? siblings.get(index - 1) : null;
    }

    /** Next younger sibling, or {@code null}. */
    public Person getYoungerSibling() {
        List<Person> siblings = getSiblingsInBirthOrder();
        int index = siblings.indexOf(this);
        return index >= 0 && index < siblings.size() - 1 ? siblings.get(index + 1) : null;
    }

    /**
     * Sorts by birth date. Persons without a readable birth date go to the end; among them
     * (and for equal dates) the file order is kept.
     */
    static List<Person> sortByBirth(List<Person> persons) {
        return persons.stream()
                .sorted(Comparator.comparing(Person::getBirthSortKey,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** Sort key of the birth date (YYYYMMDD), or {@code null}. */
    Integer getBirthSortKey() {
        return birth == null ? null : GedcomDate.sortKey(birth.date());
    }

    // --- "Known: none" and conflicts -------------------------------------

    /** Known that the person has no children. */
    public boolean hasNoChildrenFlag() {
        return noChildren;
    }

    /** Known that the person has no siblings. */
    public boolean hasNoSiblingsFlag() {
        return noSiblings;
    }

    /** Siblings without the person themselves, in birth order. */
    public List<Person> getSiblings() {
        List<Person> siblings = new ArrayList<>(getSiblingsInBirthOrder());
        siblings.remove(this);
        return siblings;
    }

    /** Recorded children that contradict "no children" (empty if there is no conflict). */
    public List<Person> getNoChildrenConflicts() {
        return noChildren ? getChildren() : List.of();
    }

    /**
     * Parents whose further children contradict "no siblings"
     * (empty if there is no conflict).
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

    /** {@code true} if the person is involved in any conflict. */
    public boolean hasConflict() {
        if (!getNoChildrenConflicts().isEmpty() || !getNoSiblingsConflicts().isEmpty()) {
            return true;
        }
        // Other side: a parent says "no children" ...
        if (parentFamilies.stream().flatMap(f -> java.util.stream.Stream.of(f.getHusband(), f.getWife()))
                .anyMatch(p -> p != null && p.hasNoChildrenFlag())) {
            return true;
        }
        // ... or an own child says "no siblings" but has some.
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

    /** Year of birth, if it can be read from the date. */
    public String getBirthYear() {
        return year(birth);
    }

    /** Year of death, if it can be read from the date. */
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

    /** Surname between the slashes, e.g. {@code Anna /Schmidt/} → "Schmidt", otherwise {@code null}. */
    static String surnameOf(String rawName) {
        int slash = rawName == null ? -1 : rawName.indexOf('/');
        if (slash < 0) {
            return null;
        }
        int end = rawName.indexOf('/', slash + 1);
        return (end > slash ? rawName.substring(slash + 1, end) : rawName.substring(slash + 1)).trim();
    }

    /** Further {@code NAME} with {@code TYPE birth} (or {@code maiden}), or {@code null}. */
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

    /** The baptism: {@code BAPM}, or {@code CHR} if only that exists. */
    static GedcomNode baptismNode(GedcomNode person) {
        return person.child(BAPTISM_TAG).or(() -> person.child(CHRISTENING_TAG)).orElse(null);
    }

    @Override
    public String toString() {
        return getFullName();
    }
}
