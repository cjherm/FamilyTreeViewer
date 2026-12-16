package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The family circle of a person for the family tree view: parents, the next older and the
 * next younger sibling, partners with the shared children. Grandparents and grandchildren
 * come from {@link #grandparents(Person)} and {@link #grandchildren(Person)}.
 *
 * @param person         the person in the centre
 * @param father         father or {@code null}
 * @param mother         mother or {@code null}
 * @param olderSibling   next older sibling or {@code null}
 * @param youngerSibling next younger sibling or {@code null}
 * @param moreOlder      number of further older siblings that are not shown
 * @param moreYounger    number of further younger siblings that are not shown
 * @param partnerships   partnerships in file order
 */
public record FamilyCircle(Person person, Person father, Person mother,
                           Person olderSibling, Person youngerSibling,
                           int moreOlder, int moreYounger, List<Partnership> partnerships) {

    /**
     * A partnership of the person with the shared children.
     *
     * @param partner  partner, or {@code null} if unknown (then children only)
     * @param married  whether a marriage is recorded
     * @param divorced whether the partnership is divorced
     * @param children shared children, sorted by birth
     */
    public record Partnership(Person partner, boolean married, boolean divorced, List<Person> children) {
    }

    /** Family circle of the person (sibling order as in the person view). */
    public static FamilyCircle of(Person person) {
        List<Person> siblings = person.getSiblingsInBirthOrder();
        int index = siblings.indexOf(person);
        int older = Math.max(index, 0);
        int younger = index < 0 ? 0 : siblings.size() - index - 1;
        return new FamilyCircle(person, person.getFather(), person.getMother(),
                older > 0 ? siblings.get(index - 1) : null,
                younger > 0 ? siblings.get(index + 1) : null,
                Math.max(older - 1, 0), Math.max(younger - 1, 0),
                partnerships(person));
    }

    /**
     * Groups the person's families by partner (several families with the same partner form
     * one partnership). Families without partner and without children are left out; a child
     * listed in several families only counts for the first one.
     */
    private static List<Partnership> partnerships(Person person) {
        Map<Person, List<Person>> childrenByPartner = new LinkedHashMap<>();
        Map<Person, Boolean> married = new LinkedHashMap<>();
        Map<Person, Boolean> divorced = new LinkedHashMap<>();
        List<Person> withoutPartner = new ArrayList<>();
        Set<Person> seen = new HashSet<>();
        for (Family family : person.getSpouseFamilies()) {
            Person partner = family.getPartnerOf(person);
            List<Person> target = partner == null ? withoutPartner
                    : childrenByPartner.computeIfAbsent(partner, p -> new ArrayList<>());
            if (partner != null) {
                married.merge(partner, family.getMarriage() != null, Boolean::logicalOr);
                // several families with the same partner: divorced only if all of them are divorced
                divorced.merge(partner, family.isDivorced(), Boolean::logicalAnd);
            }
            family.getChildren().stream().filter(seen::add).forEach(target::add);
        }
        List<Partnership> result = new ArrayList<>();
        childrenByPartner.forEach((partner, children) ->
                result.add(new Partnership(partner, married.get(partner), divorced.get(partner),
                        Person.sortByBirth(children))));
        if (!withoutPartner.isEmpty()) {
            result.add(new Partnership(null, false, false, Person.sortByBirth(withoutPartner)));
        }
        return List.copyOf(result);
    }

    public boolean hasParents() {
        return father != null || mother != null;
    }

    /** All children from all partnerships. */
    public List<Person> children() {
        return partnerships.stream().flatMap(p -> p.children().stream()).toList();
    }

    /** Father and mother of the person, as far as recorded (father first). */
    public static List<Person> grandparents(Person parent) {
        List<Person> result = new ArrayList<>(2);
        if (parent.getFather() != null) {
            result.add(parent.getFather());
        }
        if (parent.getMother() != null) {
            result.add(parent.getMother());
        }
        return result;
    }

    /** Children of the person (= grandchildren from their parents' point of view), sorted by birth. */
    public static List<Person> grandchildren(Person child) {
        return Person.sortByBirth(child.getChildren());
    }
}
