package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Family links entered in the edit dialog: checks, linking, creating and unlinking, as one undo step. */
class FamilyLinksTest {

    private FamilyTree tree;
    private Person heinrich;
    private Person anna;
    private Person karl;
    private Person gertrud;
    private Person peter;
    private Person sabine;
    private Person lukas;
    private Person lena;

    @BeforeEach
    void setUp() {
        tree = TestData.sampleTree();
        heinrich = tree.getPerson("@I1@");
        anna = tree.getPerson("@I2@");
        karl = tree.getPerson("@I3@");
        gertrud = tree.getPerson("@I5@");
        peter = tree.getPerson("@I6@");
        sabine = tree.getPerson("@I8@");
        lukas = tree.getPerson("@I9@");
        lena = tree.getPerson("@I11@");
    }

    private List<String> dump() {
        List<String> lines = new ArrayList<>();
        tree.getRecords().forEach(r -> dump(r, lines));
        return lines;
    }

    private static void dump(GedcomNode node, List<String> lines) {
        lines.add(node.toString());
        node.getChildren().forEach(c -> dump(c, lines));
    }

    private void apply(Person person, FamilyLinks links) {
        assertTrue(tree.updatePerson(person, PersonData.of(person), Set.of(), null, links));
    }

    @Test
    void impossibleLinks() {
        assertEquals(Optional.of(FamilyTree.LinkProblem.SELF),
                FamilyTree.linkProblem(karl, FamilyTree.Relation.PARTNER, karl));
        assertEquals(Optional.of(FamilyTree.LinkProblem.ALREADY_RELATED),
                FamilyTree.linkProblem(karl, FamilyTree.Relation.SIBLING, heinrich));
        assertEquals(Optional.of(FamilyTree.LinkProblem.HAS_PARENTS),
                FamilyTree.linkProblem(karl, FamilyTree.Relation.CHILD, lukas));
        assertEquals(Optional.of(FamilyTree.LinkProblem.ANCESTOR),
                FamilyTree.linkProblem(lena, FamilyTree.Relation.CHILD, heinrich));
        assertEquals(Optional.of(FamilyTree.LinkProblem.DESCENDANT),
                FamilyTree.linkProblem(heinrich, FamilyTree.Relation.FATHER, lena));
        assertEquals(Optional.empty(), FamilyTree.linkProblem(lukas, FamilyTree.Relation.PARTNER, lena));
    }

    @Test
    void newPartnerIsCreatedAndUndoneInOneStep() {
        List<String> before = dump();
        FamilyLinks links = new FamilyLinks().linkNew(FamilyTree.Relation.PARTNER, " Max   Beispiel ", null);
        apply(sabine, links);

        assertEquals(1, links.created().size());
        Person max = links.created().get(0).person();
        assertEquals("Max", max.getGivenName());
        assertEquals("Beispiel", max.getSurname());
        assertEquals(Sex.MALE, max.getSex()); // Sabine is a woman
        assertSame(max, sabine.getSpouseFamilies().get(0).getPartnerOf(sabine));
        assertSame(max, sabine.getSpouseFamilies().get(0).getHusband());

        tree.undo();
        assertEquals(before, dump());
        tree.redo();
        assertEquals(1, tree.getPerson("@I8@").getSpouseFamilies().size());
    }

    @Test
    void newPartnershipGetsItsDatesInTheSameStep() {
        List<String> before = dump();
        PersonData.Partnership dates = new PersonData.Partnership(null, null, new Event("12 MAY 2001", "Ulm"),
                true, new Event("2010", null));
        apply(sabine, new FamilyLinks().linkNewPartner("Max Beispiel", dates));

        Family family = sabine.getSpouseFamilies().get(0);
        assertEquals("12 MAY 2001", family.getMarriage().date());
        assertEquals("Ulm", family.getMarriage().place());
        assertTrue(family.isDivorced());
        assertEquals("2010", family.getDivorce().date());
        assertNull(family.getEngagement());

        tree.undo();
        assertEquals(before, dump());
    }

    @Test
    void existingPersonAsPartnerWithoutDates() {
        apply(lukas, new FamilyLinks().linkPartner(lena, null));

        Family family = lukas.getSpouseFamilies().get(0);
        assertSame(lena, family.getPartnerOf(lukas));
        assertNull(family.getMarriage());
        assertFalse(family.isDivorced());
    }

    @Test
    void parentsWhoArePartnersTakeTheChildIntoTheirFamily() {
        FamilyTree.NewPerson added = tree.addPerson();
        Person child = added.person();
        PersonData data = PersonData.of(child);
        added.commit(data, null, new FamilyLinks()
                .link(FamilyTree.Relation.FATHER, heinrich, null)
                .link(FamilyTree.Relation.MOTHER, anna, null));

        assertSame(heinrich, child.getFather());
        assertSame(anna, child.getMother());
        assertEquals(1, heinrich.getSpouseFamilies().size()); // no second family of the two
        assertTrue(karl.getSiblings().contains(child));
    }

    @Test
    void unlinkingAPartnerKeepsTheFamilyWithTheChild() {
        List<String> before = dump();
        apply(gertrud, new FamilyLinks().unlink(peter));

        assertTrue(peter.getSpouseFamilies().isEmpty());
        assertNull(lukas.getFather());
        assertSame(gertrud, lukas.getMother());

        tree.undo();
        assertEquals(before, dump());
    }

    @Test
    void unlinkingTheOnlyChildOfASingleParentRemovesTheFamily() {
        apply(sabine, new FamilyLinks().linkNew(FamilyTree.Relation.CHILD, "Paul", null));
        Person paul = sabine.getChildren().get(0);
        int families = tree.getFamilies().size();

        apply(sabine, new FamilyLinks().unlink(paul));

        assertTrue(sabine.getSpouseFamilies().isEmpty());
        assertEquals(families - 1, tree.getFamilies().size());
        assertTrue(tree.getPersons().contains(paul)); // only the link is gone
    }

    @Test
    void newChildWithOneWordGetsTheSuggestedSurname() {
        FamilyLinks links = new FamilyLinks().linkNew(FamilyTree.Relation.CHILD, "Paul", null);
        apply(sabine, links);

        Person paul = links.created().get(0).person();
        assertEquals("Paul", paul.getGivenName());
        assertEquals("Müller", paul.getSurname());
        assertEquals(List.of(paul), sabine.getChildren());
        assertNull(sabine.getSpouseFamilies().get(0).getPartnerOf(sabine));
    }

    @Test
    void existingSiblingWithoutParentsJoinsTheParentsFamily() {
        FamilyTree.NewPerson added = tree.addPerson();
        Person loner = added.person();
        added.commit(PersonData.of(loner), null);

        apply(lukas, new FamilyLinks().link(FamilyTree.Relation.SIBLING, loner, null));

        assertSame(gertrud, loner.getMother());
        assertTrue(lukas.getSiblings().contains(loner));
    }

    @Test
    void existingChildInAPartnership() {
        FamilyTree.NewPerson added = tree.addPerson();
        Person child = added.person();
        added.commit(PersonData.of(child), null);
        Family withPeter = gertrud.getSpouseFamilies().get(0);

        apply(gertrud, new FamilyLinks().link(FamilyTree.Relation.CHILD, child, withPeter));

        assertSame(peter, child.getFather());
        assertTrue(lukas.getSiblings().contains(child));
    }

    @Test
    void childOfAPartnershipRemovedInTheSameEditGetsAFamilyOfItsOwn() {
        FamilyLinks first = new FamilyLinks().linkNew(FamilyTree.Relation.PARTNER, "Max Beispiel", null);
        apply(sabine, first);
        Person max = first.created().get(0).person();
        Family withMax = sabine.getSpouseFamilies().get(0);

        FamilyLinks second = new FamilyLinks().unlink(max).linkNew(FamilyTree.Relation.CHILD, "Paul", withMax);
        apply(sabine, second);

        Person paul = second.created().get(0).person();
        assertSame(sabine, paul.getMother());
        assertNull(paul.getFather());
        assertTrue(max.getSpouseFamilies().isEmpty());
    }

    @Test
    void onlyPlausiblePersonsAreSuggestedAsParentsAndChildren() {
        Person thomas = tree.getPerson("@I7@"); // man, 1974
        // father: a man born before the person
        assertTrue(FamilyTree.fitsAs(karl, FamilyTree.Relation.FATHER, heinrich));
        assertFalse(FamilyTree.fitsAs(karl, FamilyTree.Relation.FATHER, anna)); // a woman
        assertFalse(FamilyTree.fitsAs(karl, FamilyTree.Relation.FATHER, peter)); // a man, but born 1949
        // mother: a woman born before the person
        assertTrue(FamilyTree.fitsAs(karl, FamilyTree.Relation.MOTHER, anna));
        assertFalse(FamilyTree.fitsAs(lena, FamilyTree.Relation.MOTHER, lena)); // not born before herself
        // child: born after the person
        assertTrue(FamilyTree.fitsAs(karl, FamilyTree.Relation.CHILD, thomas));
        assertFalse(FamilyTree.fitsAs(karl, FamilyTree.Relation.CHILD, heinrich));
        assertTrue(FamilyTree.fitsAs(karl, FamilyTree.Relation.CHILD, lukas)); // "about 1980"
        // other relations are not filtered
        assertTrue(FamilyTree.fitsAs(lena, FamilyTree.Relation.PARTNER, heinrich));
        assertTrue(FamilyTree.fitsAs(lena, FamilyTree.Relation.SIBLING, heinrich));
    }

    @Test
    void withoutBirthDateOnlyTheSexCounts() {
        FamilyTree.NewPerson added = tree.addPerson();
        Person unknown = added.person();
        PersonData d = PersonData.of(unknown);
        added.commit(new PersonData("Otto", "", Sex.MALE, null, null, false, null, null, null, d.notes(), false,
                false, null, null, null, null, null, d.partnerships(), d.education(), d.occupations()), null);

        assertTrue(FamilyTree.fitsAs(lena, FamilyTree.Relation.FATHER, unknown));
        assertFalse(FamilyTree.fitsAs(lena, FamilyTree.Relation.MOTHER, unknown));
        assertTrue(FamilyTree.fitsAs(heinrich, FamilyTree.Relation.CHILD, unknown));
        assertTrue(FamilyTree.fitsAs(unknown, FamilyTree.Relation.CHILD, heinrich));
    }

    @Test
    void nameIsSplitAtTheLastWord() {
        assertArrayEquals(new String[] {"Anna Maria", "Schmidt"}, FamilyLinks.split(" Anna  Maria Schmidt "));
        assertArrayEquals(new String[] {"Paul", ""}, FamilyLinks.split("Paul"));
    }

    @Test
    void deletingAChildIsPartOfTheSameUndoStep() {
        List<String> before = dump();
        apply(heinrich, new FamilyLinks().delete(karl));

        assertFalse(tree.getPersons().contains(karl));
        assertFalse(heinrich.getSpouseFamilies().stream().anyMatch(f -> f.getChildren().contains(karl)));

        tree.undo();
        assertEquals(before, dump());
    }
}
