package de.familytreeviewer.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Der Familienkreis einer Person für die Stammbaum-Ansicht: Eltern, je ein nächstälteres
 * und nächstjüngeres Geschwister, Partner mit den gemeinsamen Kindern. Großeltern und Enkel
 * liefern {@link #grandparents(Person)} und {@link #grandchildren(Person)}.
 *
 * @param person         die Person in der Mitte
 * @param father         Vater oder {@code null}
 * @param mother         Mutter oder {@code null}
 * @param olderSibling   nächstälteres Geschwister oder {@code null}
 * @param youngerSibling nächstjüngeres Geschwister oder {@code null}
 * @param moreOlder      Anzahl weiterer, nicht gezeigter älterer Geschwister
 * @param moreYounger    Anzahl weiterer, nicht gezeigter jüngerer Geschwister
 * @param partnerships   Partnerschaften in der Reihenfolge der Datei
 */
public record FamilyCircle(Person person, Person father, Person mother,
                           Person olderSibling, Person youngerSibling,
                           int moreOlder, int moreYounger, List<Partnership> partnerships) {

    /**
     * Eine Partnerschaft der Person mit den gemeinsamen Kindern.
     *
     * @param partner  Partner oder {@code null}, wenn unbekannt (dann nur Kinder)
     * @param married  ob eine Heirat erfasst ist
     * @param divorced ob die Partnerschaft geschieden ist
     * @param children gemeinsame Kinder, nach Geburt sortiert
     */
    public record Partnership(Person partner, boolean married, boolean divorced, List<Person> children) {
    }

    /** Familienkreis der Person (Geschwisterreihenfolge wie in der Personenansicht). */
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
     * Fasst die Familien der Person nach Partner zusammen (mehrere Familien mit demselben
     * Partner ergeben eine Partnerschaft). Familien ohne Partner und ohne Kinder entfallen;
     * ein Kind, das in mehreren Familien steht, zählt nur bei der ersten.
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
                // mehrere Familien mit demselben Partner: geschieden nur, wenn alle geschieden sind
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

    /** Alle Kinder aus allen Partnerschaften. */
    public List<Person> children() {
        return partnerships.stream().flatMap(p -> p.children().stream()).toList();
    }

    /** Vater und Mutter der Person, soweit erfasst (Vater zuerst). */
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

    /** Kinder der Person (= Enkel aus Sicht ihrer Eltern), nach Geburt sortiert. */
    public static List<Person> grandchildren(Person child) {
        return Person.sortByBirth(child.getChildren());
    }
}
