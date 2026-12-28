package cjherm.familytreeviewer.model;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Groups of relatives around a person, for choosing several persons at once. The person is always included. */
public final class Relatives {

    private Relatives() {
    }

    /** The person with parents, grandparents and so on. */
    public static Set<Person> ancestors(Person person) {
        Set<Person> found = new LinkedHashSet<>(List.of(person));
        Deque<Person> open = new ArrayDeque<>(found);
        while (!open.isEmpty()) {
            for (Family family : open.remove().getParentFamilies()) {
                add(family.getHusband(), found, open);
                add(family.getWife(), found, open);
            }
        }
        return found;
    }

    /** The person with children, grandchildren and so on, and the partners of all of them. */
    public static Set<Person> descendants(Person person) {
        return descendants(List.of(person));
    }

    /** The whole branch: the ancestors, all their descendants, and the partners of all of them. */
    public static Set<Person> branch(Person person) {
        return descendants(ancestors(person));
    }

    private static Set<Person> descendants(Collection<Person> start) {
        // partners are kept apart: their other partnerships do not belong here
        Set<Person> found = new LinkedHashSet<>(start);
        Set<Person> partners = new LinkedHashSet<>();
        Deque<Person> open = new ArrayDeque<>(found);
        while (!open.isEmpty()) {
            Person next = open.remove();
            for (Family family : next.getSpouseFamilies()) {
                Person partner = family.getPartnerOf(next);
                if (partner != null) {
                    partners.add(partner);
                }
                family.getChildren().forEach(child -> add(child, found, open));
            }
        }
        found.addAll(partners);
        return found;
    }

    private static void add(Person person, Set<Person> found, Deque<Person> open) {
        if (person != null && found.add(person)) {
            open.add(person);
        }
    }
}
