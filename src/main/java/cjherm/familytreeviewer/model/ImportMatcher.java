package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Finds the persons of a chronicle to import who are already here. The names have to be the same (surname or birth
 * name), and:
 * <ul>
 *   <li>in a copy of the same chronicle, the identifier;</li>
 *   <li>otherwise the date of birth has to fit ({@code 1920} fits {@code 14 MAR 1920});</li>
 *   <li>if one is missing or they differ, a parent, partner or child has to be the same. The same parents are not
 *       enough for clearly different births: a child was often named after one who had died.</li>
 * </ul>
 * With several candidates the person counts as new.
 */
final class ImportMatcher {

    private final FamilyTree own;
    private final FamilyTree other;
    private final Map<String, List<Person>> ownByName = new HashMap<>();
    /** Person of the other chronicle → person here. */
    private final Map<Person, Person> matches = new LinkedHashMap<>();
    private final Set<Person> taken = new HashSet<>();

    private ImportMatcher(FamilyTree own, FamilyTree other) {
        this.own = own;
        this.other = other;
        for (Person person : own.getPersons()) {
            names(person).forEach(n -> ownByName.computeIfAbsent(n, k -> new ArrayList<>()).add(person));
        }
    }

    static Map<Person, Person> match(FamilyTree own, FamilyTree other) {
        ImportMatcher matcher = new ImportMatcher(own, other);
        if (own.getChronicleId() != null && own.getChronicleId().equals(other.getChronicleId())) {
            matcher.matchIdentifiers();
        }
        matcher.matchUnique((mine, theirs) -> ImportFacts.births(mine, theirs) == ImportFacts.Births.FIT);
        while (matcher.matchUnique(matcher::relativesAgree)) {
            // each person found can be the evidence for the next one
        }
        return matcher.matches;
    }

    private void matchIdentifiers() {
        for (Person person : other.getPersons()) {
            Person mine = own.getPerson(person.getId());
            if (mine != null && sameName(mine, person)) {
                add(mine, person);
            }
        }
    }

    /** Matches all pairs that fit and of which neither person has a second candidate. */
    private boolean matchUnique(BiPredicate<Person, Person> fits) {
        Map<Person, List<Person>> found = new LinkedHashMap<>();
        Map<Person, Integer> uses = new HashMap<>();
        for (Person person : other.getPersons()) {
            if (matches.containsKey(person)) {
                continue;
            }
            Set<Person> candidates = new LinkedHashSet<>();
            names(person).forEach(n -> candidates.addAll(ownByName.getOrDefault(n, List.of())));
            List<Person> fitting = candidates.stream().filter(c -> !taken.contains(c) && fits.test(c, person)).toList();
            fitting.forEach(c -> uses.merge(c, 1, Integer::sum));
            found.put(person, fitting);
        }
        boolean any = false;
        for (Map.Entry<Person, List<Person>> entry : found.entrySet()) {
            if (entry.getValue().size() == 1 && uses.get(entry.getValue().get(0)) == 1) {
                add(entry.getValue().get(0), entry.getKey());
                any = true;
            }
        }
        return any;
    }

    private void add(Person mine, Person theirs) {
        matches.put(theirs, mine);
        taken.add(mine);
    }

    private boolean relativesAgree(Person mine, Person theirs) {
        boolean different = ImportFacts.births(mine, theirs) == ImportFacts.Births.DIFFERENT;
        return anySame(partners(mine), partners(theirs), different)
                || anySame(mine.getChildren(), theirs.getChildren(), different)
                || (!different || ImportFacts.birthsClose(mine, theirs))
                && anySame(parents(mine), parents(theirs), different);
    }

    /** @param certain only persons already matched count, not just the same name */
    private boolean anySame(Collection<Person> mine, Collection<Person> theirs, boolean certain) {
        return theirs.stream().anyMatch(t -> mine.stream().anyMatch(m -> matches.containsKey(t)
                ? matches.get(t) == m
                : !certain && !taken.contains(m) && sameName(m, t)
                        && ImportFacts.births(m, t) != ImportFacts.Births.DIFFERENT));
    }

    private static List<Person> partners(Person person) {
        return person.getSpouseFamilies().stream().map(f -> f.getPartnerOf(person)).filter(p -> p != null).toList();
    }

    private static List<Person> parents(Person person) {
        return person.getParentFamilies().stream().flatMap(f -> ImportComparison.partners(f).stream()).toList();
    }

    private static boolean sameName(Person a, Person b) {
        return names(a).stream().anyMatch(names(b)::contains);
    }

    /** Given name with the surname and with the birth name; empty if a part is missing. */
    private static Set<String> names(Person person) {
        Set<String> names = new LinkedHashSet<>();
        String given = ImportFacts.normal(person.getGivenName());
        for (String surname : new String[] {person.getSurname(), person.getBirthSurname()}) {
            if (!given.isEmpty() && !ImportFacts.normal(surname).isEmpty()) {
                names.add(given + "|" + ImportFacts.normal(surname));
            }
        }
        return names;
    }
}
