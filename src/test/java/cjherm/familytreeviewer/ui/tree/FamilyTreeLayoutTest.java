package cjherm.familytreeviewer.ui.tree;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.FamilyCircle;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Sex;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static cjherm.familytreeviewer.ui.tree.FamilyTreeLayout.CARD_HEIGHT;
import static cjherm.familytreeviewer.ui.tree.FamilyTreeLayout.CARD_WIDTH;
import static cjherm.familytreeviewer.ui.tree.FamilyTreeLayout.ROW_GAP;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyTreeLayoutTest {

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = TestData.sampleTree();
    }

    private static FamilyTreeLayout.Card card(FamilyTreeLayout layout, Person person) {
        return layout.cards().stream().filter(c -> c.person() == person).findFirst().orElseThrow();
    }

    @Test
    void karlWithParentsWifeSisterChildrenAndGrandchild() {
        Person karl = tree.getPerson("@I3@");
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl);

        // parents above, their (missing) parents as placeholders above them
        double parentTop = CARD_HEIGHT + ROW_GAP;
        double centerTop = 2 * (CARD_HEIGHT + ROW_GAP);
        assertEquals(new FamilyTreeLayout.Card(karl, FamilyTreeLayout.Role.CENTER, -CARD_WIDTH / 2, centerTop, true),
                card(layout, karl));
        // parents side by side above the person, far enough apart for two grandparent slots each
        assertEquals(new FamilyTreeLayout.Card(tree.getPerson("@I1@"), FamilyTreeLayout.Role.FATHER, -367.5, parentTop,
                true), card(layout, tree.getPerson("@I1@")));
        assertEquals(new FamilyTreeLayout.Card(tree.getPerson("@I2@"), FamilyTreeLayout.Role.MOTHER, 142.5, parentTop,
                true), card(layout, tree.getPerson("@I2@")));
        // the younger sister right of the wife
        FamilyTreeLayout.Card gertrud = card(layout, tree.getPerson("@I5@"));
        assertEquals(FamilyTreeLayout.Role.YOUNGER_SIBLING, gertrud.role());
        assertEquals(centerTop, gertrud.y());
        // children one row lower, grandchild below them
        for (String id : List.of("@I7@", "@I8@")) {
            FamilyTreeLayout.Card child = card(layout, tree.getPerson(id));
            assertEquals(FamilyTreeLayout.Role.CHILD, child.role());
            assertEquals(centerTop + CARD_HEIGHT + ROW_GAP, child.y());
            assertTrue(child.focus());
        }
        assertTrue(layout.cards().stream().anyMatch(c -> c.role() == FamilyTreeLayout.Role.GRANDCHILD
                && c.y() == centerTop + 2 * (CARD_HEIGHT + ROW_GAP)));
        assertTrue(layout.cards().stream().anyMatch(c -> c.role() == FamilyTreeLayout.Role.SPOUSE));
        assertTrue(layout.more().isEmpty());
    }

    @Test
    void cardsNeverOverlapAndStayInsideTheBounds() {
        for (Person person : tree.getPersons()) {
            FamilyTreeLayout layout = FamilyTreeLayout.of(person);
            assertEquals(1, layout.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.CENTER).count());
            // real cards and placeholders as {x, y}
            List<double[]> cards = new ArrayList<>();
            layout.cards().forEach(c -> cards.add(new double[] {c.x(), c.y()}));
            layout.placeholders().forEach(p -> cards.add(new double[] {p.x(), p.y()}));
            for (int i = 0; i < cards.size(); i++) {
                double[] a = cards.get(i);
                assertTrue(a[0] >= layout.minX() && a[0] + CARD_WIDTH <= layout.maxX()
                        && a[1] + CARD_HEIGHT <= layout.maxY(), person.getId() + " " + Arrays.toString(a));
                for (int j = i + 1; j < cards.size(); j++) {
                    double[] b = cards.get(j);
                    boolean overlap = a[0] < b[0] + CARD_WIDTH && b[0] < a[0] + CARD_WIDTH
                            && a[1] < b[1] + CARD_HEIGHT && b[1] < a[1] + CARD_HEIGHT;
                    assertFalse(overlap, person.getId() + ": " + Arrays.toString(a) + " / " + Arrays.toString(b));
                }
            }
        }
    }

    @Test
    void focusAreaCoversPersonParentsAndChildren() {
        Person karl = tree.getPerson("@I3@");
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl);
        double minX = layout.cards().stream().filter(FamilyTreeLayout.Card::focus)
                .mapToDouble(FamilyTreeLayout.Card::x).min().orElseThrow();
        double maxX = layout.cards().stream().filter(FamilyTreeLayout.Card::focus)
                .mapToDouble(c -> c.x() + CARD_WIDTH).max().orElseThrow();
        double parentTop = CARD_HEIGHT + ROW_GAP;
        assertArrayEquals(new double[] {minX, maxX, parentTop, parentTop + 2 * (CARD_HEIGHT + ROW_GAP) + CARD_HEIGHT},
                layout.focusBounds());
    }

    @Test
    void everyRecordedAncestorShowsTwoParents() {
        for (Person person : tree.getPersons()) {
            FamilyTreeLayout layout = FamilyTreeLayout.of(person);
            long parents = layout.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.FATHER
                    || c.role() == FamilyTreeLayout.Role.MOTHER).count()
                    + layout.placeholders().stream().filter(p -> p.role() == FamilyTreeLayout.Role.FATHER
                    || p.role() == FamilyTreeLayout.Role.MOTHER).count();
            assertEquals(2, parents, person.getId());
            // two grandparent slots per recorded parent, none above a missing one
            FamilyCircle circle = FamilyCircle.of(person);
            int recordedParents = (circle.father() == null ? 0 : 1) + (circle.mother() == null ? 0 : 1);
            long grandparents = layout.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.GRANDPARENT).count()
                    + layout.placeholders().stream().filter(p -> p.role() == FamilyTreeLayout.Role.GRANDPARENT).count();
            assertEquals(2L * recordedParents, grandparents, person.getId());
        }
    }

    @Test
    void everyPartnerShowsTwoParentsInTheParentsRow() {
        for (Person person : tree.getPersons()) {
            FamilyTreeLayout layout = FamilyTreeLayout.of(person);
            long partners = layout.cards().stream().filter(c -> switch (c.role()) {
                case PARTNER, SPOUSE, EX_PARTNER, EX_SPOUSE -> true;
                default -> false;
            }).count();
            double parentTop = layout.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.FATHER
                    || c.role() == FamilyTreeLayout.Role.MOTHER).mapToDouble(FamilyTreeLayout.Card::y)
                    .findFirst().orElse(layout.placeholders().get(0).y());
            List<Double> inLaws = new ArrayList<>();
            layout.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.PARENT_IN_LAW)
                    .forEach(c -> inLaws.add(c.y()));
            layout.placeholders().stream().filter(p -> p.role() == FamilyTreeLayout.Role.PARENT_IN_LAW)
                    .forEach(p -> inLaws.add(p.y()));
            assertEquals(2 * partners, inLaws.size(), person.getId());
            assertTrue(inLaws.stream().allMatch(y -> y == parentTop), person.getId());
        }
    }

    @Test
    void missingParentsArePlaceholdersInTheirSlot() {
        Person karl = tree.getPerson("@I3@");
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl);
        // Karl's parents are recorded, their parents are not: grandfather and grandmother above each parent
        assertEquals(List.of(Sex.MALE, Sex.FEMALE, Sex.MALE, Sex.FEMALE), layout.placeholders().stream()
                .filter(p -> p.role() == FamilyTreeLayout.Role.GRANDPARENT).map(FamilyTreeLayout.Placeholder::sex).toList());
        assertTrue(layout.placeholders().stream().filter(p -> p.role() == FamilyTreeLayout.Role.GRANDPARENT)
                .allMatch(p -> p.y() == 0));
        assertTrue(layout.lines().stream().anyMatch(FamilyTreeLayout.Connector::dashed));

        Person founder = tree.getPersons().stream().filter(p -> !FamilyCircle.of(p).hasParents())
                .findFirst().orElseThrow();
        FamilyTreeLayout top = FamilyTreeLayout.of(founder);
        // no parents: father and mother slots in the first row, nothing above them
        assertEquals(List.of(FamilyTreeLayout.Role.FATHER, FamilyTreeLayout.Role.MOTHER), top.placeholders().stream()
                .map(FamilyTreeLayout.Placeholder::role).filter(r -> r != FamilyTreeLayout.Role.PARENT_IN_LAW).toList());
        assertTrue(top.placeholders().stream().allMatch(p -> p.y() == 0));
        assertEquals(CARD_HEIGHT + ROW_GAP, card(top, founder).y());
    }
}
