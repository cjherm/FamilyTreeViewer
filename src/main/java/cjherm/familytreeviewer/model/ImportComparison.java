package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.model.ImportFacts.Relation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Compares another chronicle with this one before an import: which of its persons are already here (see
 * {@link ImportMatcher}), whether they have more data there, and what contradicts. Only {@link #select} decides what is
 * imported; nothing is changed here.
 */
public final class ImportComparison {

    /** How a person of the other chronicle relates to this one. */
    public enum Status {
        NEW,
        /** Already here with the same or more data. */
        PRESENT,
        /** Already here; the other chronicle knows more, and nothing contradicts. */
        PARTIAL,
        /** Already here, and something contradicts. */
        CONFLICT
    }

    /** What contradicts. */
    public enum Fact {
        NAME, BIRTH_NAME, SEX, NAME_DAY, BIRTH, BAPTISM, FIRST_COMMUNION, CONFIRMATION, DEATH, ENGAGEMENT, MARRIAGE,
        DIVORCE, PARENTS
    }

    /** Which part of the {@link Fact}. */
    public enum Part { VALUE, DATE, PLACE }

    /**
     * A contradiction.
     *
     * @param record  identifier of the person or family in the other chronicle
     * @param own     the value here (raw, e.g. a GEDCOM date; for parents their names)
     * @param other   the value there
     * @param partner for facts of a family: the partner's name, otherwise {@code null}
     */
    public record Difference(String record, Fact fact, Part part, String own, String other, String partner) {
        /** The same contradiction, also if seen from the other partner. */
        public boolean sameAs(Difference d) {
            return record.equals(d.record) && fact == d.fact && part == d.part;
        }
    }

    /** What the user decided about a {@link Difference}. */
    public enum Choice {
        IMPORTED,
        /** A value entered by the user. */
        OTHER,
        /** Left empty. */
        NONE
    }

    /**
     * The decision about a contradiction; without one the own value stays.
     *
     * @param value for {@link Choice#OTHER}: the value in GEDCOM format (a name as {@code Given /Surname/}, a birth name
     *              only the surname), otherwise {@code null}. Not possible for sex and parents.
     */
    public record Resolution(Difference difference, Choice choice, String value) {
        public static Resolution imported(Difference difference) {
            return new Resolution(difference, Choice.IMPORTED, null);
        }

        public static Resolution none(Difference difference) {
            return new Resolution(difference, Choice.NONE, null);
        }

        public static Resolution other(Difference difference, String value) {
            return new Resolution(difference, Choice.OTHER, value);
        }
    }

    /** A change of a record here, and the contradiction to be decided before ({@code null}: none). */
    private record Possible(ImportSelection.Change change, Difference difference) {
    }

    private static final Set<String> FILE_RECORDS = Set.of("HEAD", "TRLR", "SUBM", "SUBN");
    /** What other programs note about a record; no data of the person or family. */
    private static final Set<String> RECORD_NOTES = Set.of("CHAN", "RIN", "REFN", "_UID");
    private static final Set<String> MEMBER_TAGS = Set.of("HUSB", "WIFE", "CHIL", "NCHI");
    /** Compared one by one, or belonging to the families. */
    private static final Set<String> PERSON_TAGS = Set.of("SEX", "FAMS", "FAMC", "NCHI", Person.NAME_DAY_TAG,
            Person.NO_SIBLINGS_TAG, Person.LIFE_TEXT_TAG, Activity.EDUCATION_TAG, Activity.OCCUPATION_TAG, "NOTE");

    private final FamilyTree own;
    private final FamilyTree other;
    private final List<GedcomNode> records;
    private final ChronicleData data;
    private final Map<String, GedcomNode> ownRecords;
    private final Map<String, GedcomNode> otherRecords;
    private final Map<Person, Person> matches;
    /** Family of the other chronicle → the same family here. */
    private final Map<Family, Family> families = new HashMap<>();
    private final Map<Person, List<Possible>> personChanges = new HashMap<>();
    private final Map<Family, List<Possible>> familyChanges = new HashMap<>();
    /** Persons already here who would get a link to another person who is here too. */
    private final Set<Person> newLinks = new HashSet<>();
    private final Map<Person, Difference> parents = new HashMap<>();
    private final Map<Person, Status> statuses = new HashMap<>();
    /** Identifier of a family in the other chronicle → here. */
    private final Map<String, String> familyIds = new HashMap<>();
    /** Files here by fingerprint and size. */
    private final Map<String, MediaItem> ownMedia = new HashMap<>();
    /** Content → identifier of the notes, sources etc. here. */
    private final Map<String, String> ownShared = new HashMap<>();

    private ImportComparison(FamilyTree own, FamilyTree other, List<GedcomNode> records, ChronicleData data,
                             Map<Person, Person> matches) {
        this.own = own;
        this.other = other;
        this.records = records;
        this.data = data;
        this.matches = matches;
        this.ownRecords = byId(own.getRecords());
        this.otherRecords = byId(records);
        for (MediaItem item : own.getChronicleData().getMediaItems()) {
            if (item.fingerprint() != null) {
                ownMedia.putIfAbsent(item.fingerprint() + " " + item.size(), item);
            }
        }
        findFamilies();
        families.forEach((theirs, mine) -> familyIds.put(theirs.getId(), mine.getId()));
        for (GedcomNode record : own.getRecords()) {
            if (record.getXref() != null && isShared(record)) {
                ownShared.putIfAbsent(content(record, ownRecords, false, 0), record.getXref());
            }
        }
        matches.forEach((theirs, mine) -> personChanges.put(theirs, comparePerson(mine, theirs)));
        families.forEach((theirs, mine) -> familyChanges.put(theirs, compareFamily(mine, theirs)));
        other.getFamilies().forEach(this::compareLinks);
    }

    /** @param data the other chronicle's media; with sizes and fingerprints, so the same files are recognised */
    public static ImportComparison of(FamilyTree own, List<GedcomNode> records, ChronicleData data) {
        FamilyTree other = FamilyTree.of(records);
        return new ImportComparison(own, other, records, data, ImportMatcher.match(own, other));
    }

    /** The same comparison with some persons taken for new ones although they look like persons here. */
    public ImportComparison withNewPersons(Set<String> ids) {
        Map<Person, Person> rest = new LinkedHashMap<>(matches);
        rest.keySet().removeIf(p -> ids.contains(p.getId()));
        return new ImportComparison(own, other, records, data, rest);
    }

    private static Map<String, GedcomNode> byId(List<GedcomNode> records) {
        Map<String, GedcomNode> result = new HashMap<>();
        records.stream().filter(r -> r.getXref() != null).forEach(r -> result.putIfAbsent(r.getXref(), r));
        return result;
    }

    /** The other chronicle, only for looking at it. */
    public FamilyTree other() {
        return other;
    }

    public Status status(Person person) {
        return statuses.computeIfAbsent(person, this::findStatus);
    }

    private Status findStatus(Person person) {
        if (!matches.containsKey(person)) {
            return Status.NEW;
        }
        if (!differences(person).isEmpty()) {
            return Status.CONFLICT;
        }
        boolean more = !personChanges.get(person).isEmpty() || newLinks.contains(person) || hasNewMedia(person)
                || person.getSpouseFamilies().stream().anyMatch(f -> !familyChanges.getOrDefault(f, List.of()).isEmpty());
        return more ? Status.PARTIAL : Status.PRESENT;
    }

    /** The person here who is the same, or {@code null}. */
    public Person match(Person person) {
        return matches.get(person);
    }

    /** Everything that contradicts for a person, including the facts of the partnerships. */
    public List<Difference> differences(Person person) {
        List<Difference> result = new ArrayList<>();
        personChanges.getOrDefault(person, List.of()).stream().map(Possible::difference).filter(Objects::nonNull)
                .forEach(result::add);
        if (parents.containsKey(person)) {
            result.add(parents.get(person));
        }
        for (Family family : person.getSpouseFamilies()) {
            Person partner = family.getPartnerOf(person);
            familyChanges.getOrDefault(family, List.of()).stream().map(Possible::difference).filter(Objects::nonNull)
                    .map(d -> new Difference(d.record(), d.fact(), d.part(), d.own(), d.other(),
                            partner == null ? null : partner.getFullName()))
                    .forEach(result::add);
        }
        List<Difference> distinct = new ArrayList<>();
        result.stream().filter(d -> distinct.stream().noneMatch(d::sameAs)).forEach(distinct::add);
        return distinct;
    }

    /**
     * The contradictions to be decided for the chosen persons, in the order of the file. One that concerns both partners
     * appears only once, if possible with the partner who has others as well.
     */
    public Map<Person, List<Difference>> undecided(Set<String> chosen) {
        Map<Person, List<Difference>> all = new LinkedHashMap<>();
        for (Person person : other.getPersons()) {
            if (matches.containsKey(person) && (chosen == null || chosen.contains(person.getId()))) {
                all.put(person, differences(person).stream().filter(d -> d.fact() != Fact.PARENTS
                        || person.getParentFamilies().stream().flatMap(f -> partners(f).stream())
                        .anyMatch(p -> isKnown(p, chosen))).toList());
            }
        }
        List<Person> order = new ArrayList<>(all.keySet());
        order.sort(Comparator.comparing(p -> all.get(p).stream().noneMatch(d -> d.record().equals(p.getId()))));
        List<Difference> seen = new ArrayList<>();
        Map<Person, List<Difference>> open = new HashMap<>();
        for (Person person : order) {
            List<Difference> rest = all.get(person).stream().filter(d -> seen.stream().noneMatch(d::sameAs)).toList();
            seen.addAll(rest);
            open.put(person, rest);
        }
        Map<Person, List<Difference>> result = new LinkedHashMap<>();
        all.keySet().stream().filter(p -> !open.get(p).isEmpty()).forEach(p -> result.put(p, open.get(p)));
        return result;
    }

    private boolean isKnown(Person person, Set<String> chosen) {
        return chosen == null || chosen.contains(person.getId()) || matches.containsKey(person);
    }

    // --- The same families ----------------------------------------------------------

    static List<Person> partners(Family family) {
        List<Person> partners = new ArrayList<>();
        if (family.getHusband() != null) {
            partners.add(family.getHusband());
        }
        if (family.getWife() != null) {
            partners.add(family.getWife());
        }
        return partners;
    }

    /** The persons here where there are some, the others as they are. */
    private Set<Person> mapped(Collection<Person> persons) {
        return persons.stream().map(p -> matches.getOrDefault(p, p)).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void findFamilies() {
        Set<Family> used = new HashSet<>();
        // both partners are the same: certain, so these go first
        findFamilies(used, (mine, theirs) -> {
            Set<Person> partners = mapped(partners(theirs));
            return partners.size() == 2 && partners.equals(new HashSet<>(partners(mine)));
        });
        // one partner may be unknown in one of the two, but a child or the marriage is the same
        findFamilies(used, (mine, theirs) -> {
            Set<Person> partners = mapped(partners(theirs));
            Set<Person> all = new HashSet<>(partners(mine));
            boolean common = partners.stream().anyMatch(all::contains);
            all.addAll(partners);
            return all.size() <= 2 && (mapped(theirs.getChildren()).stream().anyMatch(mine.getChildren()::contains)
                    || common && sameMarriage(mine, theirs));
        });
    }

    private static boolean sameMarriage(Family mine, Family theirs) {
        String a = mine.getMarriage() == null ? null : mine.getMarriage().date();
        String b = theirs.getMarriage() == null ? null : theirs.getMarriage().date();
        return a != null && b != null && ImportFacts.dates(a, b) != Relation.DIFFERENT;
    }

    private void findFamilies(Set<Family> used, BiFunction<Family, Family, Boolean> same) {
        for (Family theirs : other.getFamilies()) {
            if (families.containsKey(theirs)) {
                continue;
            }
            Set<Family> candidates = new LinkedHashSet<>();
            partners(theirs).stream().map(matches::get).filter(Objects::nonNull)
                    .forEach(p -> candidates.addAll(p.getSpouseFamilies()));
            theirs.getChildren().stream().map(matches::get).filter(Objects::nonNull)
                    .forEach(p -> candidates.addAll(p.getParentFamilies()));
            candidates.stream().filter(c -> !used.contains(c) && same.apply(c, theirs)).findFirst().ifPresent(mine -> {
                families.put(theirs, mine);
                used.add(mine);
            });
        }
    }

    /** Links between two persons who are both here, and children with other parents here. */
    private void compareLinks(Family theirs) {
        Family mine = families.get(theirs);
        List<Person> partners = partners(theirs);
        List<Person> known = partners.stream().filter(matches::containsKey).toList();
        Set<Person> here = mine == null ? Set.of() : new HashSet<>(partners(mine));
        if (known.size() == 2 && !known.stream().allMatch(p -> here.contains(matches.get(p)))) {
            newLinks.addAll(known);
        }
        if (mine == null && partners.size() == 1 && known.size() == 1 && hasOwnData(theirs.getNode())) {
            newLinks.addAll(known); // e.g. a marriage with an unknown partner
        }
        for (Person child : theirs.getChildren()) {
            Person childHere = matches.get(child);
            if (childHere == null || partners.isEmpty() || mine != null && mine.getChildren().contains(childHere)) {
                continue;
            }
            List<Person> parentsHere = childHere.getParentFamilies().stream().flatMap(f -> partners(f).stream()).toList();
            if (!parentsHere.isEmpty()) {
                parents.putIfAbsent(child, new Difference(child.getId(), Fact.PARENTS, Part.VALUE, names(parentsHere),
                        names(partners), null));
            } else if (!known.isEmpty()) {
                newLinks.add(child);
            }
        }
    }

    private static String names(List<Person> persons) {
        return persons.stream().map(p -> p.getFullName().isEmpty() ? "?" : p.getFullName())
                .collect(Collectors.joining(", "));
    }

    // --- Comparing records ------------------------------------------------------------

    private List<Possible> comparePerson(Person mine, Person theirs) {
        List<Possible> found = new ArrayList<>();
        GedcomNode a = mine.getNode();
        GedcomNode b = theirs.getNode();
        String id = theirs.getId();
        Set<GedcomNode> done = new HashSet<>();
        compareNames(found, mine, theirs, done);

        if (theirs.getSex() != Sex.UNKNOWN && mine.getSex() != theirs.getSex()) {
            GedcomNode sexHere = a.child("SEX").orElse(null);
            GedcomNode sex = b.child("SEX").orElseThrow();
            Difference d = mine.getSex() == Sex.UNKNOWN ? null
                    : new Difference(id, Fact.SEX, Part.VALUE, mine.getSex().name(), theirs.getSex().name(), null);
            found.add(new Possible(put(a, a, sexHere, sex), d));
        }
        if (theirs.getNameDay() != null && !theirs.getNameDay().equals(mine.getNameDay())) {
            GedcomNode dayHere = a.child(Person.NAME_DAY_TAG).orElse(null);
            GedcomNode day = b.child(Person.NAME_DAY_TAG).orElseThrow();
            Difference d = dayHere == null ? null
                    : new Difference(id, Fact.NAME_DAY, Part.VALUE, dayHere.getValue(), day.getValue(), null);
            found.add(new Possible(put(a, a, dayHere, day), d));
        }
        event(found, id, Fact.BIRTH, a, first(a, "BIRT"), first(b, "BIRT"), done);
        event(found, id, Fact.BAPTISM, a, Person.baptismNode(a), Person.baptismNode(b), done);
        event(found, id, Fact.FIRST_COMMUNION, a, first(a, Person.FIRST_COMMUNION_TAG),
                first(b, Person.FIRST_COMMUNION_TAG), done);
        event(found, id, Fact.CONFIRMATION, a, first(a, Person.CONFIRMATION_TAG), first(b, Person.CONFIRMATION_TAG), done);
        event(found, id, Fact.DEATH, a, first(a, "DEAT"), first(b, "DEAT"), done);
        activities(found, a, b, Activity.EDUCATION_TAG);
        activities(found, a, b, Activity.OCCUPATION_TAG);
        notes(found, a, b);
        if (theirs.hasNoChildrenFlag() && !mine.hasNoChildrenFlag() && mine.getChildren().isEmpty()) {
            GedcomNode here = a.child("NCHI").orElse(null);
            found.add(new Possible(put(a, a, here, b.child("NCHI").orElseThrow()), null));
        }
        if (theirs.hasNoSiblingsFlag() && !mine.hasNoSiblingsFlag() && mine.getSiblings().isEmpty()) {
            found.add(new Possible(put(a, a, null, b.child(Person.NO_SIBLINGS_TAG).orElseThrow()), null));
        }
        if (theirs.getLifeText() != null && mine.getLifeText() == null) { // an own text here stays
            GedcomNode here = a.child(Person.LIFE_TEXT_TAG).orElse(null);
            found.add(new Possible(put(a, a, here, b.child(Person.LIFE_TEXT_TAG).orElseThrow()), null));
        }
        others(found, a, a, b, c -> PERSON_TAGS.contains(c.getTag()) || done.contains(c));
        return found;
    }

    private void compareNames(List<Possible> found, Person mine, Person theirs, Set<GedcomNode> done) {
        GedcomNode a = mine.getNode();
        GedcomNode b = theirs.getNode();
        GedcomNode nameHere = first(a, "NAME");
        GedcomNode name = first(b, "NAME");
        GedcomNode birthHere = Person.birthNameNode(a);
        GedcomNode birth = Person.birthNameNode(b);
        b.children("NAME").stream().filter(n -> n == name || n == birth).forEach(done::add);
        String surname = ImportFacts.normal(theirs.getSurname());
        boolean sameGiven = ImportFacts.normal(mine.getGivenName()).equals(ImportFacts.normal(theirs.getGivenName()));
        boolean sameSurname = ImportFacts.normal(mine.getSurname()).equals(surname);
        // "Anna Schmidt" there, "Anna Müller née Schmidt" here: only less is known there
        boolean onlyBirthName = theirs.getBirthSurname() == null && !surname.isEmpty()
                && surname.equals(ImportFacts.normal(mine.getBirthSurname()));
        if (name == null || nameHere == null) {
            return;
        }
        Difference otherName = null;
        if (!sameGiven || !sameSurname && !onlyBirthName) {
            otherName = new Difference(theirs.getId(), Fact.NAME, Part.VALUE, mine.getFullName(), theirs.getFullName(),
                    null);
            found.add(new Possible(put(a, a, nameHere, name), otherName));
        } else if (sameSurname) {
            // e.g. a nickname or title
            for (GedcomNode part : name.getChildren()) {
                if (!Set.of("GIVN", "SURN", "TYPE").contains(part.getTag()) && nameHere.child(part.getTag()).isEmpty()) {
                    found.add(new Possible(put(a, nameHere, null, part), null));
                }
            }
        }
        if (theirs.getBirthSurname() != null && birth != null && birth != name) {
            Relation relation = ImportFacts.texts(mine.getBirthSurname(), theirs.getBirthSurname());
            if (relation == Relation.MORE) {
                // "Anna Schmidt" here, "Anna Müller née Schmidt" there: belongs to the decision about the name
                boolean isSurname = ImportFacts.normal(mine.getSurname())
                        .equals(ImportFacts.normal(theirs.getBirthSurname()));
                if (!isSurname || otherName != null) {
                    found.add(new Possible(put(a, a, birthHere, birth), isSurname ? otherName : null));
                }
            } else if (relation == Relation.DIFFERENT && birthHere != null) {
                found.add(new Possible(put(a, a, birthHere, birth), new Difference(theirs.getId(), Fact.BIRTH_NAME,
                        Part.VALUE, mine.getBirthSurname(), theirs.getBirthSurname(), null)));
            }
        }
    }

    private List<Possible> compareFamily(Family mine, Family theirs) {
        List<Possible> found = new ArrayList<>();
        GedcomNode a = mine.getNode();
        GedcomNode b = theirs.getNode();
        Set<GedcomNode> done = new HashSet<>();
        event(found, theirs.getId(), Fact.ENGAGEMENT, a, first(a, "ENGA"), first(b, "ENGA"), done);
        event(found, theirs.getId(), Fact.MARRIAGE, a, first(a, "MARR"), first(b, "MARR"), done);
        event(found, theirs.getId(), Fact.DIVORCE, a, first(a, "DIV"), first(b, "DIV"), done);
        others(found, a, a, b, c -> MEMBER_TAGS.contains(c.getTag()) || done.contains(c));
        return found;
    }

    private static GedcomNode first(GedcomNode node, String tag) {
        return node.child(tag).orElse(null);
    }

    private static ImportSelection.Change put(GedcomNode root, GedcomNode parent, GedcomNode here, GedcomNode line) {
        return here == null ? new ImportSelection.Add(root, parent, line) : new ImportSelection.Replace(root, here, line, false);
    }

    private void event(List<Possible> found, String record, Fact fact, GedcomNode root, GedcomNode here,
                       GedcomNode there, Set<GedcomNode> done) {
        if (there == null) {
            return;
        }
        done.add(there);
        if (here == null) {
            boolean empty = there.getChildren().isEmpty() && there.getValue().isBlank()
                    && fact != Fact.DEATH && fact != Fact.DIVORCE && fact != Fact.MARRIAGE;
            if (!empty) {
                found.add(new Possible(put(root, root, null, there), null));
            }
            return;
        }
        part(found, record, fact, Part.DATE, root, here, there, "DATE", ImportFacts::dates);
        part(found, record, fact, Part.PLACE, root, here, there, "PLAC", ImportFacts::places);
        others(found, root, here, there, c -> c.getTag().equals("DATE") || c.getTag().equals("PLAC"));
    }

    /** One value of an event or activity; {@code fact == null}: a different value was already ruled out. */
    private void part(List<Possible> found, String record, Fact fact, Part part, GedcomNode root, GedcomNode here,
                      GedcomNode there, String tag, BiFunction<String, String, Relation> compare) {
        GedcomNode line = first(there, tag);
        if (line == null) {
            return;
        }
        GedcomNode lineHere = first(here, tag);
        String value = lineHere == null ? null : lineHere.getValue();
        Relation relation = compare.apply(value, line.getValue());
        if (relation == Relation.MORE) {
            found.add(new Possible(put(root, here, lineHere, line), null));
        } else if (relation == Relation.DIFFERENT) {
            found.add(new Possible(put(root, here, lineHere, line),
                    new Difference(record, fact, part, value, line.getValue(), null)));
        } else if (relation == Relation.SAME && lineHere != null) {
            // e.g. the coordinates of the place
            for (GedcomNode detail : line.getChildren()) {
                if (lineHere.child(detail.getTag()).isEmpty()) {
                    found.add(new Possible(put(root, lineHere, null, detail), null));
                }
            }
        }
    }

    /** Education and occupations: a person can have several, so nothing contradicts. */
    private void activities(List<Possible> found, GedcomNode a, GedcomNode b, String tag) {
        for (GedcomNode there : b.children(tag)) {
            GedcomNode here = a.children(tag).stream().filter(c -> sameActivity(c, there)).findFirst().orElse(null);
            if (here == null) {
                found.add(new Possible(put(a, a, null, there), null));
                continue;
            }
            part(found, null, null, null, a, here, there, "AGNC", ImportFacts::texts);
            part(found, null, null, null, a, here, there, "DATE", ImportFacts::dates);
            part(found, null, null, null, a, here, there, "PLAC", ImportFacts::places);
            others(found, a, here, there, c -> Set.of("AGNC", "DATE", "PLAC").contains(c.getTag()));
        }
    }

    private static boolean sameActivity(GedcomNode a, GedcomNode b) {
        return ImportFacts.normal(a.getValue()).equals(ImportFacts.normal(b.getValue()))
                && ImportFacts.texts(a.childValue("AGNC"), b.childValue("AGNC")) != Relation.DIFFERENT
                && ImportFacts.dates(a.childValue("DATE"), b.childValue("DATE")) != Relation.DIFFERENT
                && ImportFacts.places(a.childValue("PLAC"), b.childValue("PLAC")) != Relation.DIFFERENT;
    }

    /** A note counts as present if a note here contains its text; a longer version replaces the shorter one. */
    private void notes(List<Possible> found, GedcomNode a, GedcomNode b) {
        Set<GedcomNode> replaced = new HashSet<>();
        for (GedcomNode there : b.children("NOTE")) {
            String text = noteText(there, otherRecords);
            if (text.isEmpty() || a.children("NOTE").stream().anyMatch(n -> noteText(n, ownRecords).contains(text))) {
                continue;
            }
            GedcomNode shorter = a.children("NOTE").stream()
                    .filter(n -> pointer(n) == null && !n.getValue().isBlank() && n.getChildren().isEmpty()
                            && text.contains(noteText(n, ownRecords)) && replaced.add(n))
                    .findFirst().orElse(null);
            found.add(new Possible(put(a, a, shorter, there), null));
        }
    }

    private static String noteText(GedcomNode note, Map<String, GedcomNode> byId) {
        GedcomNode record = pointer(note) == null ? null : byId.get(pointer(note));
        return ImportFacts.normal(record == null ? note.getValue() : record.getValue());
    }

    /** All other lines: added if there is none with the same content here. */
    private void others(List<Possible> found, GedcomNode root, GedcomNode here, GedcomNode there,
                        Predicate<GedcomNode> handled) {
        Set<String> present = here.getChildren().stream().map(c -> content(c, ownRecords, false, 0))
                .collect(Collectors.toSet());
        for (GedcomNode line : there.getChildren()) {
            if (!handled.test(line) && !RECORD_NOTES.contains(line.getTag())
                    && present.add(content(line, otherRecords, true, 0))) {
                found.add(new Possible(put(root, here, null, line), null));
            }
        }
    }

    /** The content of a line as text, with the content of the notes and sources it points to instead of identifiers. */
    private String content(GedcomNode node, Map<String, GedcomNode> byId, boolean theirs, int depth) {
        List<GedcomNode> lines = new ArrayList<>(node.getChildren());
        String value = ImportFacts.normal(node.getValue());
        GedcomNode target = pointer(node) == null ? null : byId.get(pointer(node));
        if (target != null && target != node && depth < 8) {
            if (target.getTag().equals("INDI") || target.getTag().equals("FAM")) {
                value = "@" + (theirs ? ownId(target.getXref()) : target.getXref());
            } else {
                value = ImportFacts.normal(target.getValue());
                lines.addAll(target.getChildren());
            }
        }
        return node.getTag() + "=" + value + lines.stream().filter(c -> !RECORD_NOTES.contains(c.getTag()))
                .map(c -> content(c, byId, theirs, depth + 1)).sorted().toList();
    }

    /** The identifier here of a person or family of the other chronicle. */
    private String ownId(String otherId) {
        Person person = matches.get(other.getPerson(otherId));
        if (person != null) {
            return person.getId();
        }
        return familyIds.getOrDefault(otherId, "?" + otherId);
    }

    // --- Media -----------------------------------------------------------------------

    /** The medium here with the same file, or {@code null}. */
    private MediaItem sameMedium(MediaItem item) {
        return item.fingerprint() == null ? null : ownMedia.get(item.fingerprint() + " " + item.size());
    }

    private boolean hasNewMedia(Person person) {
        return data.getMediaItems().stream().anyMatch(item -> isNewFor(item, person));
    }

    /** Whether the medium is already here, but without a date, place or description that the other chronicle has. */
    private boolean completesMedium(MediaItem item) {
        MediaItem here = sameMedium(item);
        return here != null && here.details().lacks(item.details());
    }

    /** Whether the medium gives the person here a tag or a portrait that is missing, or its details are more complete. */
    private boolean isNewFor(MediaItem item, Person person) {
        String id = matches.get(person).getId();
        MediaItem here = sameMedium(item);
        Portrait portrait = data.getPortrait(person.getId());
        return item.shows(person.getId()) && (here == null || !here.shows(id) || completesMedium(item))
                || portrait != null && portrait.file().equals(item.file())
                && own.getChronicleData().getPortrait(id) == null;
    }

    private ChronicleData mediaOf(Set<Person> chosen, Set<String> known, boolean everything) {
        ChronicleData result = new ChronicleData();
        Map<String, Person> byId = chosen.stream().collect(Collectors.toMap(Person::getId, p -> p));
        List<Portrait> portraits = data.getPortraits().stream().filter(p -> byId.containsKey(p.personId())).toList();
        Map<String, List<Portrait>> portraitsByFile = portraits.stream().collect(Collectors.groupingBy(Portrait::file));
        for (MediaItem item : data.getMediaItems()) {
            boolean wanted = everything && item.tags().isEmpty()
                    && (sameMedium(item) == null || completesMedium(item))
                    || Stream.concat(item.tags().stream().map(MediaTag::personId),
                                    portraitsByFile.getOrDefault(item.file(), List.of()).stream().map(Portrait::personId))
                            .map(byId::get).filter(Objects::nonNull)
                            .anyMatch(p -> !matches.containsKey(p) || isNewFor(item, p));
            if (wanted) {
                result.addMediaItem(new MediaItem(item.file(), item.title(),
                        item.tags().stream().filter(t -> known.contains(t.personId())).toList(), item.size(),
                        item.fingerprint(), item.quarterTurns(), item.details()));
            }
        }
        portraits.stream().filter(p -> result.getMediaItem(p.file()) != null).forEach(result::setPortrait);
        return result;
    }

    // --- The selection ------------------------------------------------------------------

    /**
     * Works out what to import.
     *
     * @param ids      identifiers of the chosen persons, {@code null} for everybody; persons already here with the same
     *                data are left alone in any case
     * @param decisions the decisions about contradictions; in the others the own value stays
     */
    public ImportSelection select(Set<String> ids, Collection<Resolution> decisions) {
        if (ids == null && matches.isEmpty()) {
            return new ImportSelection(records.stream().filter(r -> !FILE_RECORDS.contains(r.getTag())).toList(), data,
                    Map.of(), List.of(), Set.of(), 0, other.getPersons().size(), false);
        }
        return new Selecting(ids, decisions).run();
    }

    /** One run of {@link #select}. */
    private final class Selecting {
        private final boolean everything;
        private final Collection<Resolution> decisions;
        private final Set<Person> chosen = new LinkedHashSet<>();
        /** Identifiers in the other chronicle of all persons who are here after the import. */
        private final Set<String> known = new HashSet<>();
        private final List<GedcomNode> added = new ArrayList<>();
        private final List<ImportSelection.Change> changes = new ArrayList<>();
        private final Map<String, String> existing = new HashMap<>();
        /** "person family" for each membership after the import (identifiers of the other chronicle). */
        private final Set<String> memberships = new HashSet<>();

        Selecting(Set<String> ids, Collection<Resolution> decisions) {
            this.everything = ids == null;
            this.decisions = decisions;
            other.getPersons().stream().filter(p -> (ids == null || ids.contains(p.getId()))
                    && status(p) != Status.PRESENT).forEach(chosen::add);
            chosen.forEach(p -> known.add(p.getId()));
            matches.forEach((theirs, mine) -> {
                known.add(theirs.getId());
                existing.put(theirs.getId(), mine.getId());
            });
            families.forEach((theirs, mine) -> existing.put(theirs.getId(), mine.getId()));
        }

        ImportSelection run() {
            other.getFamilies().forEach(this::family);
            for (Person person : chosen) {
                if (matches.containsKey(person)) {
                    take(personChanges.get(person));
                    leaveParents(person);
                } else {
                    added.add(person.getNode());
                }
            }
            Set<GedcomNode> kept = new HashSet<>(added);
            keepReferenced(kept);
            List<GedcomNode> result = records.stream().filter(kept::contains).map(this::withoutDangling).toList();
            List<ImportSelection.Change> real = changes.stream().map(this::withoutDangling).filter(Objects::nonNull)
                    .toList();
            Set<GedcomNode> changed = real.stream().map(ImportSelection.Change::root).collect(Collectors.toSet());
            Set<String> merged = chosen.stream().filter(p -> matches.containsKey(p) && getsMore(p, changed))
                    .map(p -> matches.get(p).getId()).collect(Collectors.toSet());
            return new ImportSelection(result, mediaOf(chosen, known, everything), existing, real, merged, lostLinks(),
                    chosen.size(), !matches.isEmpty());
        }

        private boolean getsMore(Person person, Set<GedcomNode> changed) {
            Person mine = matches.get(person);
            return changed.contains(mine.getNode()) || hasNewMedia(person)
                    || mine.getSpouseFamilies().stream().anyMatch(f -> changed.contains(f.getNode()));
        }

        private void take(List<Possible> possible) {
            Set<Difference> entered = new HashSet<>();
            for (Possible p : possible) {
                Resolution decision = p.difference() == null ? null : decision(p.difference());
                if (p.difference() == null) {
                    changes.add(p.change());
                } else if (decision != null && decision.choice() == Choice.IMPORTED) {
                    changes.add(p.change() instanceof ImportSelection.Replace r
                            ? new ImportSelection.Replace(r.root(), r.target(), r.line(), true) : p.change());
                } else if (decision != null && p.change() instanceof ImportSelection.Replace r
                        && entered.add(p.difference())) {
                    changes.add(new ImportSelection.SetValue(r.root(), r.target(), decision.value()));
                }
            }
        }

        private Resolution decision(Difference difference) {
            return decisions.stream().filter(r -> r.difference().sameAs(difference)).findFirst().orElse(null);
        }

        /** "None" for the parents of a person here. */
        private void leaveParents(Person child) {
            Resolution decision = parents.containsKey(child) ? decision(parents.get(child)) : null;
            if (decision != null && decision.choice() == Choice.NONE) {
                Person here = matches.get(child);
                for (Family family : here.getParentFamilies()) {
                    changes.add(new ImportSelection.Unlink(family.getNode(), "CHIL", here.getId()));
                    changes.add(new ImportSelection.Unlink(here.getNode(), "FAMC", family.getId()));
                }
            }
        }

        private void family(Family theirs) {
            List<Person> partners = partners(theirs);
            if (partners.stream().noneMatch(chosen::contains)
                    && theirs.getChildren().stream().noneMatch(chosen::contains)) {
                return;
            }
            List<Person> knownPartners = partners.stream().filter(p -> known.contains(p.getId())).toList();
            List<Person> children = theirs.getChildren().stream().filter(c -> known.contains(c.getId()))
                    .filter(c -> !parents.containsKey(c) || !knownPartners.isEmpty() && takesParents(c)).toList();
            Family mine = families.get(theirs);
            if (mine != null) {
                if (partners.stream().anyMatch(chosen::contains)) {
                    take(familyChanges.get(theirs));
                }
                extend(mine, theirs, knownPartners, children);
            } else if (comesAlong(theirs, partners, knownPartners, children)) {
                added.add(theirs.getNode());
                knownPartners.forEach(p -> join(p, theirs, "FAMS"));
                children.forEach(c -> joinAsChild(c, theirs, null));
            }
        }

        private boolean takesParents(Person child) {
            Resolution decision = decision(parents.get(child));
            return chosen.contains(child) && decision != null && decision.choice() == Choice.IMPORTED;
        }

        private boolean comesAlong(Family family, List<Person> partners, List<Person> knownPartners,
                                   List<Person> children) {
            if (knownPartners.size() + children.size() >= 2) {
                return true;
            }
            // a person already here gets no marriage with somebody who is left out
            return knownPartners.size() == 1 && hasOwnData(family.getNode()) && chosen.contains(knownPartners.get(0))
                    && (!matches.containsKey(knownPartners.get(0)) || partners.size() == 1);
        }

        /** Adds the members missing in a family that is already here. */
        private void extend(Family mine, Family theirs, List<Person> knownPartners, List<Person> children) {
            GedcomNode node = mine.getNode();
            Set<String> free = new LinkedHashSet<>(List.of("HUSB", "WIFE"));
            free.removeIf(tag -> node.child(tag).isPresent());
            for (Person partner : knownPartners) {
                if (partners(mine).contains(matches.get(partner))) {
                    memberships.add(partner.getId() + " " + theirs.getId());
                    continue;
                }
                String wanted = partner == theirs.getHusband() ? "HUSB" : "WIFE";
                String tag = free.contains(wanted) ? wanted : free.stream().findFirst().orElse(null);
                if (tag != null) {
                    free.remove(tag);
                    changes.add(new ImportSelection.Link(node, tag, partner.getId()));
                    join(partner, theirs, "FAMS");
                }
            }
            for (Person child : children) {
                if (!mine.getChildren().contains(matches.get(child))) {
                    changes.add(new ImportSelection.Link(node, "CHIL", child.getId()));
                    joinAsChild(child, theirs, mine);
                }
            }
        }

        private void join(Person person, Family theirs, String tag) {
            memberships.add(person.getId() + " " + theirs.getId());
            if (matches.containsKey(person)) {
                changes.add(new ImportSelection.Link(matches.get(person).getNode(), tag, theirs.getId()));
            }
        }

        private void joinAsChild(Person child, Family theirs, Family mine) {
            if (parents.containsKey(child)) {
                Person here = matches.get(child);
                for (Family old : here.getParentFamilies()) {
                    if (old != mine) {
                        changes.add(new ImportSelection.Unlink(old.getNode(), "CHIL", here.getId()));
                        changes.add(new ImportSelection.Unlink(here.getNode(), "FAMC", old.getId()));
                    }
                }
            }
            join(child, theirs, "FAMC");
        }

        /**
         * Adds the notes, sources etc. that the added records and changes point to, also through each other. One with
         * the same content here is used instead.
         */
        private void keepReferenced(Set<GedcomNode> kept) {
            Deque<GedcomNode> open = new ArrayDeque<>(kept);
            changes.stream().map(c -> c instanceof ImportSelection.Add a ? a.line()
                    : c instanceof ImportSelection.Replace r ? r.line() : null).filter(Objects::nonNull).forEach(open::add);
            while (!open.isEmpty()) {
                GedcomNode node = open.remove();
                GedcomNode target = pointer(node) == null ? null : otherRecords.get(pointer(node));
                if (target != null && isShared(target) && !existing.containsKey(target.getXref())
                        && !kept.contains(target)) {
                    String same = ownShared.get(content(target, otherRecords, true, 0));
                    if (same != null) {
                        existing.put(target.getXref(), same);
                    } else {
                        kept.add(target);
                        open.add(target);
                    }
                }
                open.addAll(node.getChildren());
            }
            kept.forEach(k -> keptIds.add(k.getXref()));
        }

        private final Set<String> keptIds = new HashSet<>();

        /** A copy without the lines that point to something left out (with everything below them). */
        private GedcomNode withoutDangling(GedcomNode node) {
            GedcomNode copy = new GedcomNode(node.getLevel(), node.getXref(), node.getTag(), node.getValue());
            for (GedcomNode child : node.getChildren()) {
                if (!dangles(node, child)) {
                    copy.addChild(withoutDangling(child));
                }
            }
            return copy;
        }

        private ImportSelection.Change withoutDangling(ImportSelection.Change change) {
            if (change instanceof ImportSelection.Add add) {
                return dangles(null, add.line()) ? null
                        : new ImportSelection.Add(add.root(), add.parent(), withoutDangling(add.line()));
            }
            if (change instanceof ImportSelection.Replace replace) {
                return new ImportSelection.Replace(replace.root(), replace.target(), withoutDangling(replace.line()),
                        replace.otherValue());
            }
            return change;
        }

        private boolean dangles(GedcomNode parent, GedcomNode line) {
            String id = pointer(line);
            GedcomNode target = id == null ? null : otherRecords.get(id);
            if (target == null) {
                return false;
            }
            if (parent != null && parent.getTag().equals("INDI") && Set.of("FAMS", "FAMC").contains(line.getTag())) {
                return !memberships.contains(parent.getXref() + " " + id);
            }
            if (parent != null && parent.getTag().equals("FAM") && Set.of("HUSB", "WIFE", "CHIL").contains(line.getTag())) {
                return !memberships.contains(id + " " + parent.getXref());
            }
            return !keptIds.contains(id) && !existing.containsKey(id);
        }

        /** Pairs of partners, or parent and child, of which one is chosen and the other stays unknown here. */
        private int lostLinks() {
            Set<Set<Person>> lost = new HashSet<>();
            for (Family family : other.getFamilies()) {
                Collection<Person> members = new LinkedHashSet<>(partners(family));
                members.addAll(family.getChildren());
                for (Person partner : partners(family)) {
                    for (Person member : members) {
                        if (chosen.contains(partner) && !known.contains(member.getId())
                                || chosen.contains(member) && !known.contains(partner.getId())) {
                            lost.add(Set.of(partner, member));
                        }
                    }
                }
            }
            return lost.size();
        }
    }

    private static boolean isShared(GedcomNode record) {
        return !record.getTag().equals("INDI") && !record.getTag().equals("FAM")
                && !FILE_RECORDS.contains(record.getTag());
    }

    /** Whether a family says more than who belongs to it. */
    private static boolean hasOwnData(GedcomNode family) {
        return family.getChildren().stream()
                .anyMatch(c -> !MEMBER_TAGS.contains(c.getTag()) && !RECORD_NOTES.contains(c.getTag()));
    }

    /** The value if it looks like an identifier ({@code @I3@}), otherwise {@code null}. */
    private static String pointer(GedcomNode node) {
        String value = node.getValue() == null ? "" : node.getValue().trim();
        return value.length() > 2 && value.startsWith("@") && value.endsWith("@") ? value : null;
    }
}
