package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Adding persons with their family links, deleting persons, and undoing both. */
class AddDeletePersonTest {

    private FamilyTree tree;
    private List<String> original;

    @BeforeEach
    void setUp() {
        tree = TestData.sampleTree();
        original = dump();
    }

    /** Every line of the file, to compare whole states. */
    private List<String> dump() {
        List<String> lines = new java.util.ArrayList<>();
        tree.getRecords().forEach(r -> dump(r, lines));
        return lines;
    }

    private static void dump(GedcomNode node, List<String> lines) {
        lines.add(node.toString());
        node.getChildren().forEach(c -> dump(c, lines));
    }

    private static PersonData named(Person person, String givenName, Sex sex) {
        PersonData d = PersonData.of(person);
        return new PersonData(givenName, d.surname(), sex, d.birthDate(), d.birthPlace(), d.deceased(),
                d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), d.noChildren(), d.noSiblings(), d.nameDay(),
                d.birthSurname(), d.baptism(), d.firstCommunion(), d.confirmation(), d.partnerships(), d.education(),
                d.occupations());
    }

    private Person add(Person relative, FamilyTree.Relation relation, Family family, String givenName) {
        FamilyTree.NewPerson added = tree.addPerson(relative, relation, family);
        added.commit(named(added.person(), givenName, added.person().getSex()), null);
        return added.person();
    }

    @Test
    void addingAFatherCreatesTheParentsFamily() {
        Person ingrid = tree.getPerson("@I4@");
        FamilyTree.NewPerson added = tree.addPerson(ingrid, FamilyTree.Relation.FATHER, null);
        Person father = added.person();
        // suggested before the dialog: male, the child's surname
        assertEquals("@I12@", father.getId());
        assertEquals(Sex.MALE, father.getSex());
        assertEquals("Weber", father.getSurname());
        assertSame(father, ingrid.getFather());
        assertFalse(tree.canUndo());

        added.commit(named(father, "Otto", Sex.MALE), null);
        assertEquals("Otto Weber", father.getFullName());
        assertEquals("@F5@", ingrid.getParentFamilies().get(0).getId());
        assertEquals("TRLR", tree.getRecords().get(tree.getRecords().size() - 1).getTag());
        assertEquals("„Otto Weber“ hinzufügen", cjherm.familytreeviewer.ui.format.EditText.of(
                tree.getUndoDescription()));

        tree.undo();
        assertEquals(original, dump());
        assertNull(tree.getPerson("@I12@"));
        assertNull(ingrid.getFather());
        tree.redo();
        assertSame(father, tree.getPerson("@I12@"));
        assertSame(father, ingrid.getFather());
        assertEquals("Otto Weber", father.getFullName());
    }

    @Test
    void cancellingLeavesNoTrace() {
        Person ingrid = tree.getPerson("@I4@");
        FamilyTree.NewPerson added = tree.addPerson(ingrid, FamilyTree.Relation.SIBLING, null);
        assertEquals(12, tree.getPersons().size());
        added.cancel();
        assertEquals(original, dump());
        assertEquals(11, tree.getPersons().size());
        assertTrue(ingrid.getParentFamilies().isEmpty());
        assertFalse(tree.canUndo());
        assertThrows(IllegalStateException.class, () -> added.commit(PersonData.of(ingrid), null));
    }

    @Test
    void theMotherJoinsTheFathersFamily() {
        Person ingrid = tree.getPerson("@I4@");
        Person father = add(ingrid, FamilyTree.Relation.FATHER, null, "Otto");
        Person mother = add(ingrid, FamilyTree.Relation.MOTHER, null, "Erna");
        assertEquals(Sex.FEMALE, mother.getSex());
        assertEquals("", mother.getSurname());
        assertSame(mother, ingrid.getMother());
        Family parents = ingrid.getParentFamilies().get(0);
        assertSame(father, parents.getHusband());
        assertSame(mother, parents.getWife());
        assertEquals(1, ingrid.getParentFamilies().size());
        // a third parent is not possible
        assertThrows(IllegalStateException.class, () -> tree.addPerson(ingrid, FamilyTree.Relation.FATHER, null));
    }

    @Test
    void aPartnerGetsANewFamily() {
        Person sabine = tree.getPerson("@I8@");
        Person partner = add(sabine, FamilyTree.Relation.PARTNER, null, "Jan");
        assertEquals(Sex.MALE, partner.getSex());
        Family family = sabine.getSpouseFamilies().get(0);
        assertSame(partner, family.getHusband());
        assertSame(sabine, family.getWife());
        assertEquals(List.of(family), partner.getSpouseFamilies());
    }

    @Test
    void theEnteredSexDecidesHusbandAndWife() {
        // a relative of unknown sex stands in the husband's line until the partner turns out to be a man
        FamilyTree.NewPerson first = tree.addPerson();
        first.commit(named(first.person(), "Kim", Sex.UNKNOWN), null);
        Person kim = first.person();
        FamilyTree.NewPerson added = tree.addPerson(kim, FamilyTree.Relation.PARTNER, null);
        Family family = kim.getSpouseFamilies().get(0);
        assertSame(kim, family.getHusband());
        added.commit(named(added.person(), "Paul", Sex.MALE), null);
        assertSame(added.person(), family.getHusband());
        assertSame(kim, family.getWife());

        // same sex: nobody is moved
        Person lukas = tree.getPerson("@I9@");
        Person partner = add(lukas, FamilyTree.Relation.PARTNER, null, "Tom");
        FamilyTree.NewPerson changed = tree.addPerson(lukas, FamilyTree.Relation.PARTNER, null);
        changed.commit(named(changed.person(), "Max", Sex.MALE), null);
        Family second = lukas.getSpouseFamilies().get(1);
        assertSame(lukas, second.getHusband());
        assertSame(changed.person(), second.getWife());
        assertEquals(Sex.FEMALE, partner.getSex());
    }

    @Test
    void aChildJoinsThePartnershipAndClearsTheFlag() {
        Person karl = tree.getPerson("@I3@");
        tree.updatePerson(karl, PersonData.of(karl).withNoChildren(true));
        Family withIngrid = karl.getSpouseFamilies().get(0);
        Person child = add(karl, FamilyTree.Relation.CHILD, withIngrid, "Klara");
        assertEquals("Müller", child.getSurname());
        assertTrue(withIngrid.getChildren().contains(child));
        assertFalse(karl.hasNoChildrenFlag());
        tree.undo();
        assertTrue(karl.hasNoChildrenFlag());
        assertEquals(2, withIngrid.getChildren().size());
    }

    @Test
    void aChildWithAnUnknownPartnerGetsAFamilyOfItsOwn() {
        Person karl = tree.getPerson("@I3@");
        Person child = add(karl, FamilyTree.Relation.CHILD, null, "Max");
        Family family = child.getParentFamilies().get(0);
        assertSame(karl, family.getHusband());
        assertNull(family.getWife());
        assertEquals(2, karl.getSpouseFamilies().size());
    }

    @Test
    void aSiblingJoinsTheParentsFamily() {
        Person lena = tree.getPerson("@I11@");
        tree.updatePerson(lena, PersonData.of(lena).withNoSiblings(true));
        Person sister = add(lena, FamilyTree.Relation.SIBLING, null, "Mia");
        assertEquals(lena.getParentFamilies(), sister.getParentFamilies());
        assertEquals("Müller", sister.getSurname());
        assertFalse(lena.hasNoSiblingsFlag());

        // without parents: a family without partners holds the two
        Person ingrid = tree.getPerson("@I4@");
        Person brother = add(ingrid, FamilyTree.Relation.SIBLING, null, "Rolf");
        Family family = ingrid.getParentFamilies().get(0);
        assertEquals(List.of(ingrid, brother), family.getChildren());
        assertNull(family.getHusband());
    }

    @Test
    void anUnrelatedPerson() {
        FamilyTree.NewPerson added = tree.addPerson();
        added.commit(named(added.person(), "Eva", Sex.FEMALE), null);
        assertEquals("Eva", added.person().getFullName());
        assertTrue(added.person().getParentFamilies().isEmpty());
        tree.undo();
        assertEquals(original, dump());
    }

    @Test
    void deletingRemovesEveryReference() {
        Person karl = tree.getPerson("@I3@");
        MediaItem image = new MediaItem("media/a.jpg", "Familie",
                List.of(new MediaTag("@I3@", 0.5, 0.5), MediaTag.withoutPosition("@I4@")));
        tree.editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(image));
        tree.editMedia(EditDescription.Media.added(1), d -> d.setPortrait(new Portrait("@I3@", "media/a.jpg", 0.5,
                0.5, 0.3)));
        List<String> before = dump();

        tree.deletePerson(karl);
        assertNull(tree.getPerson("@I3@"));
        assertTrue(dump().stream().noneMatch(line -> line.contains("@I3@")));
        Person ingrid = tree.getPerson("@I4@");
        // Karl's family with Ingrid still connects her and the children
        assertEquals(2, ingrid.getChildren().size());
        assertEquals(List.of(tree.getPerson("@I5@")), tree.getPerson("@I1@").getChildren());
        assertNull(tree.getChronicleData().getPortrait("@I3@"));
        assertFalse(tree.getChronicleData().getMediaItem("media/a.jpg").shows("@I3@"));
        assertTrue(tree.getChronicleData().getMediaItem("media/a.jpg").shows("@I4@"));
        assertEquals("„Karl Müller“ löschen", cjherm.familytreeviewer.ui.format.EditText.of(
                tree.getUndoDescription()));

        tree.undo();
        assertEquals(before, dump());
        assertSame(karl, tree.getPerson("@I3@"));
        assertSame(karl, ingrid.getSpouseFamilies().get(0).getHusband());
        assertTrue(tree.getChronicleData().getMediaItem("media/a.jpg").shows("@I3@"));
        assertEquals(0.3, tree.getChronicleData().getPortrait("@I3@").size());
    }

    @Test
    void familiesLeftWithOneMemberAreRemoved() {
        Person sabine = tree.getPerson("@I8@");
        Person partner = add(sabine, FamilyTree.Relation.PARTNER, null, "Jan");
        List<String> withPartner = dump();
        tree.deletePerson(partner);
        assertTrue(sabine.getSpouseFamilies().isEmpty());
        assertEquals(original, dump());
        tree.undo();
        assertEquals(withPartner, dump());
        assertSame(partner, sabine.getSpouseFamilies().get(0).getHusband());
    }
}
