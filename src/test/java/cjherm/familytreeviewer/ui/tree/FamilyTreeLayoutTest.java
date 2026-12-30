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
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl, 2, 2);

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
            assertNoOverlap(FamilyTreeLayout.of(person, 2, 2), person.getId());
            assertNoOverlap(FamilyTreeLayout.of(person, FamilyTreeLayout.MAX_UP, FamilyTreeLayout.MAX_DOWN),
                    person.getId() + " (all generations)");
        }
    }

    private static void assertNoOverlap(FamilyTreeLayout layout, String label) {
        assertEquals(1, layout.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.CENTER).count());
        // real cards and placeholders as {x, y}
        List<double[]> cards = new ArrayList<>();
        layout.cards().forEach(c -> cards.add(new double[] {c.x(), c.y()}));
        layout.placeholders().forEach(p -> cards.add(new double[] {p.x(), p.y()}));
        for (int i = 0; i < cards.size(); i++) {
            double[] a = cards.get(i);
            assertTrue(a[0] >= layout.minX() && a[0] + CARD_WIDTH <= layout.maxX()
                    && a[1] + CARD_HEIGHT <= layout.maxY(), label + " " + Arrays.toString(a));
            for (int j = i + 1; j < cards.size(); j++) {
                double[] b = cards.get(j);
                boolean overlap = a[0] < b[0] + CARD_WIDTH - 0.001 && b[0] < a[0] + CARD_WIDTH - 0.001
                        && a[1] < b[1] + CARD_HEIGHT && b[1] < a[1] + CARD_HEIGHT;
                assertFalse(overlap, label + ": " + Arrays.toString(a) + " / " + Arrays.toString(b));
            }
        }
    }

    /**
     * A family over many generations: person @P1@ with a full line of ancestors (every ancestor has both parents up
     * to {@code up} generations, except that the mother of the first father is missing) and {@code children}
     * children per person for {@code down} generations.
     */
    private static FamilyTree deepTree(int up, int down, int children) throws Exception {
        StringBuilder ged = new StringBuilder("0 HEAD\n");
        int[] next = {1};
        int[] families = {1};
        java.util.function.IntFunction<String> person = sex -> {
            String id = "@P" + next[0]++ + "@";
            ged.append("0 ").append(id).append(" INDI\n1 NAME P").append(id.replace("@", ""))
                    .append(" /Test/\n1 SEX ").append(sex == 0 ? "M" : "F").append('\n');
            return id;
        };
        String root = person.apply(0);
        // ancestors, generation by generation
        List<String> generation = List.of(root);
        for (int g = 1; g <= up; g++) {
            List<String> parents = new ArrayList<>();
            for (String child : generation) {
                String father = person.apply(0);
                boolean noMother = g == 2 && child.equals(generation.get(0)) && generation.size() > 1;
                String mother = noMother ? null : person.apply(1);
                ged.append("0 @F").append(families[0]++).append("@ FAM\n1 HUSB ").append(father).append('\n');
                if (mother != null) {
                    ged.append("1 WIFE ").append(mother).append('\n');
                }
                ged.append("1 CHIL ").append(child).append('\n');
                parents.add(father);
                if (mother != null) {
                    parents.add(mother);
                }
            }
            generation = parents;
        }
        // descendants
        generation = List.of(root);
        for (int g = 1; g <= down; g++) {
            List<String> next2 = new ArrayList<>();
            for (String parent : generation) {
                List<String> kids = new ArrayList<>();
                for (int c = 0; c < children; c++) {
                    kids.add(person.apply(c % 2)); // records first: a line after them would belong to them
                }
                ged.append("0 @F").append(families[0]++).append("@ FAM\n1 HUSB ").append(parent).append('\n');
                kids.forEach(k -> ged.append("1 CHIL ").append(k).append('\n'));
                next2.addAll(kids);
            }
            generation = next2;
        }
        ged.append("0 TRLR\n");
        return FamilyTree.of(new cjherm.familytreeviewer.gedcom.GedcomParser().parse(ged.toString()));
    }

    @Test
    void moreGenerationsNeverOverlap() throws Exception {
        FamilyTree deep = deepTree(6, 5, 3);
        for (Person person : deep.getPersons()) {
            for (int[] g : new int[][] {{1, 1}, {2, 2}, {3, 3}, {5, 4}, {4, 1}}) {
                assertNoOverlap(FamilyTreeLayout.of(person, g[0], g[1]), person.getId() + " " + Arrays.toString(g));
            }
        }
    }

    @Test
    void ancestorsAndDescendantsAsFarAsChosen() throws Exception {
        FamilyTree deep = deepTree(6, 5, 2);
        Person root = deep.getPerson("@P1@");
        FamilyTreeLayout all = FamilyTreeLayout.of(root, FamilyTreeLayout.MAX_UP, FamilyTreeLayout.MAX_DOWN);
        double row = CARD_HEIGHT + ROW_GAP;
        double centerTop = 5 * row;
        assertEquals(centerTop, card(all, root).y());
        // generation g up: 2^g slots, but the father's mother is missing (a placeholder) and nothing is above her
        for (FamilyTreeLayout.Role role : List.of(FamilyTreeLayout.Role.GRANDPARENT,
                FamilyTreeLayout.Role.GREAT_GRANDPARENT, FamilyTreeLayout.Role.GREAT2_GRANDPARENT,
                FamilyTreeLayout.Role.GREAT3_GRANDPARENT)) {
            int g = role.ordinal() - FamilyTreeLayout.Role.GRANDPARENT.ordinal() + 2;
            long slots = all.cards().stream().filter(c -> c.role() == role && c.y() == centerTop - g * row).count()
                    + all.placeholders().stream().filter(p -> p.role() == role && p.y() == centerTop - g * row).count();
            assertEquals(g == 2 ? 4 : (1L << g) - (1L << (g - 2)), slots, role.name());
        }
        assertEquals(List.of(Sex.FEMALE), all.placeholders().stream()
                .filter(p -> p.role() != FamilyTreeLayout.Role.PARENT_IN_LAW).map(FamilyTreeLayout.Placeholder::sex)
                .toList());
        // generation g down: 2^g descendants
        for (FamilyTreeLayout.Role role : List.of(FamilyTreeLayout.Role.GRANDCHILD,
                FamilyTreeLayout.Role.GREAT_GRANDCHILD, FamilyTreeLayout.Role.GREAT2_GRANDCHILD)) {
            int g = role.ordinal() - FamilyTreeLayout.Role.GRANDCHILD.ordinal() + 2;
            assertEquals(1L << g, all.cards().stream()
                    .filter(c -> c.role() == role && c.y() == centerTop + g * row).count(), role.name());
        }

        FamilyTreeLayout few = FamilyTreeLayout.of(root, 1, 1);
        assertEquals(row, card(few, root).y(), "only the parents' row above");
        assertTrue(few.cards().stream().noneMatch(c -> c.role() == FamilyTreeLayout.Role.GRANDPARENT
                || c.role() == FamilyTreeLayout.Role.GRANDCHILD));
        assertTrue(few.placeholders().stream().noneMatch(p -> p.role() == FamilyTreeLayout.Role.GRANDPARENT));
        assertEquals(2, few.cards().stream().filter(c -> c.role() == FamilyTreeLayout.Role.CHILD).count());
    }

    @Test
    void allGenerationsAreShownUnlessLimited() throws Exception {
        Person root = deepTree(6, 5, 2).getPerson("@P1@");
        FamilyTreeLayout all = FamilyTreeLayout.of(root);
        assertEquals(FamilyTreeLayout.of(root, FamilyTreeLayout.MAX_UP, FamilyTreeLayout.MAX_DOWN).cards(), all.cards());
        // clamped to 1 … MAX
        assertEquals(all.cards(), FamilyTreeLayout.of(root, 99, 99).cards());
        assertEquals(FamilyTreeLayout.of(root, 1, 2).cards(), FamilyTreeLayout.of(root, 0, 2).cards());
    }

    @Test
    void focusAreaCoversPersonParentsAndChildren() {
        Person karl = tree.getPerson("@I3@");
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl, 2, 2);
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
            FamilyTreeLayout layout = FamilyTreeLayout.of(person, 2, 2);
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
            FamilyTreeLayout layout = FamilyTreeLayout.of(person, 2, 2);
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
        FamilyTreeLayout layout = FamilyTreeLayout.of(karl, 2, 2);
        // Karl's parents are recorded, their parents are not: grandfather and grandmother above each parent
        assertEquals(List.of(Sex.MALE, Sex.FEMALE, Sex.MALE, Sex.FEMALE), layout.placeholders().stream()
                .filter(p -> p.role() == FamilyTreeLayout.Role.GRANDPARENT).map(FamilyTreeLayout.Placeholder::sex).toList());
        assertTrue(layout.placeholders().stream().filter(p -> p.role() == FamilyTreeLayout.Role.GRANDPARENT)
                .allMatch(p -> p.y() == 0));
        assertTrue(layout.lines().stream().anyMatch(FamilyTreeLayout.Connector::dashed));

        Person founder = tree.getPersons().stream().filter(p -> !FamilyCircle.of(p).hasParents())
                .findFirst().orElseThrow();
        FamilyTreeLayout top = FamilyTreeLayout.of(founder, 2, 2);
        // no parents: father and mother slots in the first row, nothing above them
        assertEquals(List.of(FamilyTreeLayout.Role.FATHER, FamilyTreeLayout.Role.MOTHER), top.placeholders().stream()
                .map(FamilyTreeLayout.Placeholder::role).filter(r -> r != FamilyTreeLayout.Role.PARENT_IN_LAW).toList());
        assertTrue(top.placeholders().stream().allMatch(p -> p.y() == 0));
        assertEquals(CARD_HEIGHT + ROW_GAP, card(top, founder).y());
    }
}
