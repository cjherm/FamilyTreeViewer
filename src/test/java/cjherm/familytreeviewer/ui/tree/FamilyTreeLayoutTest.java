package cjherm.familytreeviewer.ui.tree;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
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
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
    }

    private static FamilyTreeLayout.Card card(FamilyTreeLayout layout, Person person) {
        return layout.cards().stream().filter(c -> c.person() == person).findFirst().orElseThrow();
    }

    @Test
    void karlWithParentsWifeSisterChildrenAndGrandchild() {
        Person karl = tree.getPerson("@I3@");
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl);

        double centerTop = CARD_HEIGHT + ROW_GAP; // parents above, no grandparents
        assertEquals(new FamilyTreeLayout.Card(karl, FamilyTreeLayout.Role.CENTER, -CARD_WIDTH / 2, centerTop, true),
                card(layout, karl));
        // parents side by side above the person, a partner gap apart
        assertEquals(new FamilyTreeLayout.Card(tree.getPerson("@I1@"), FamilyTreeLayout.Role.FATHER, -245, 0, true),
                card(layout, tree.getPerson("@I1@")));
        assertEquals(new FamilyTreeLayout.Card(tree.getPerson("@I2@"), FamilyTreeLayout.Role.MOTHER, 20, 0, true),
                card(layout, tree.getPerson("@I2@")));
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
            List<FamilyTreeLayout.Card> cards = layout.cards();
            assertEquals(1, cards.stream().filter(c -> c.role() == FamilyTreeLayout.Role.CENTER).count());
            for (int i = 0; i < cards.size(); i++) {
                FamilyTreeLayout.Card a = cards.get(i);
                assertTrue(a.x() >= layout.minX() && a.x() + CARD_WIDTH <= layout.maxX()
                        && a.y() + CARD_HEIGHT <= layout.maxY(), person.getId() + " " + a);
                for (int j = i + 1; j < cards.size(); j++) {
                    FamilyTreeLayout.Card b = cards.get(j);
                    boolean overlap = a.x() < b.x() + CARD_WIDTH && b.x() < a.x() + CARD_WIDTH
                            && a.y() < b.y() + CARD_HEIGHT && b.y() < a.y() + CARD_HEIGHT;
                    assertFalse(overlap, person.getId() + ": " + a + " / " + b);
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
        assertArrayEquals(new double[] {minX, maxX, 0, CARD_HEIGHT + ROW_GAP + CARD_HEIGHT + ROW_GAP + CARD_HEIGHT},
                layout.focusBounds());
    }
}
