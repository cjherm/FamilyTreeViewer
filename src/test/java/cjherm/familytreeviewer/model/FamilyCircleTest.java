package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyCircleTest {

    @Test
    void showsParentsSiblingsAndChildren() throws Exception {
        FamilyTree tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
        Person karl = tree.getPerson("@I3@");

        FamilyCircle circle = FamilyCircle.of(karl);

        assertEquals(tree.getPerson("@I1@"), circle.father());
        assertEquals(tree.getPerson("@I2@"), circle.mother());
        assertNull(circle.olderSibling());
        assertEquals(tree.getPerson("@I5@"), circle.youngerSibling()); // Gertrud
        assertEquals(0, circle.moreOlder());
        assertEquals(0, circle.moreYounger());
        assertEquals(List.of(tree.getPerson("@I7@"), tree.getPerson("@I8@")), circle.children());
    }

    @Test
    void partnersGrandparentsAndGrandchildren() throws Exception {
        FamilyTree tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
        Person karl = tree.getPerson("@I3@");
        Person thomas = tree.getPerson("@I7@");

        FamilyCircle circle = FamilyCircle.of(karl);
        assertEquals(1, circle.partnerships().size());
        FamilyCircle.Partnership partnership = circle.partnerships().get(0);
        assertEquals(tree.getPerson("@I4@"), partnership.partner()); // Ingrid
        assertTrue(partnership.married());
        assertEquals(List.of(thomas, tree.getPerson("@I8@")), partnership.children());

        // Thomas' paternal grandparents = Heinrich and Anna; Karl's granddaughter = Lena
        assertEquals(List.of(tree.getPerson("@I1@"), tree.getPerson("@I2@")), FamilyCircle.grandparents(karl));
        assertEquals(List.of(tree.getPerson("@I11@")), FamilyCircle.grandchildren(thomas));
    }

    @Test
    void childrenAreGroupedByPartner() throws Exception {
        FamilyTree tree = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @P@ INDI
                0 @X@ INDI
                0 @Y@ INDI
                0 @K1@ INDI
                0 @K2@ INDI
                0 @K3@ INDI
                0 @K4@ INDI
                0 @F1@ FAM
                1 HUSB @P@
                1 WIFE @X@
                1 CHIL @K1@
                0 @F2@ FAM
                1 HUSB @P@
                1 CHIL @K2@
                0 @F3@ FAM
                1 HUSB @P@
                1 WIFE @Y@
                1 MARR
                2 DATE 1980
                0 @F4@ FAM
                1 HUSB @P@
                1 WIFE @X@
                1 CHIL @K3@
                1 CHIL @K1@
                0 @F5@ FAM
                1 HUSB @P@
                1 CHIL @K4@
                0 TRLR
                """));

        List<FamilyCircle.Partnership> partnerships = FamilyCircle.of(tree.getPerson("@P@")).partnerships();

        assertEquals(3, partnerships.size());
        assertEquals(tree.getPerson("@X@"), partnerships.get(0).partner());
        assertFalse(partnerships.get(0).married());
        assertEquals(List.of(tree.getPerson("@K1@"), tree.getPerson("@K3@")), partnerships.get(0).children());
        assertEquals(tree.getPerson("@Y@"), partnerships.get(1).partner());
        assertTrue(partnerships.get(1).married());
        assertTrue(partnerships.get(1).children().isEmpty());
        assertNull(partnerships.get(2).partner()); // children without a known partner
        assertEquals(List.of(tree.getPerson("@K2@"), tree.getPerson("@K4@")), partnerships.get(2).children());
    }

    @Test
    void personWithoutParentsHasNoSiblings() throws Exception {
        FamilyTree tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
        FamilyCircle circle = FamilyCircle.of(tree.getPerson("@I1@"));

        assertFalse(circle.hasParents());
        assertNull(circle.olderSibling());
        assertNull(circle.youngerSibling());
        assertEquals(2, circle.children().size()); // Karl and Gertrud
    }

    @Test
    void onlyNearestSiblingsAreShownAndTheRestCounted() throws Exception {
        // children deliberately not in birth order in the file
        FamilyTree tree = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @A@ INDI
                1 BIRT
                2 DATE 1950
                0 @B@ INDI
                1 BIRT
                2 DATE 1952
                0 @C@ INDI
                1 BIRT
                2 DATE 1954
                0 @D@ INDI
                1 BIRT
                2 DATE 1956
                0 @E@ INDI
                1 BIRT
                2 DATE 1958
                0 @M@ INDI
                1 SEX F
                0 @F1@ FAM
                1 WIFE @M@
                1 CHIL @E@
                1 CHIL @C@
                1 CHIL @A@
                1 CHIL @D@
                1 CHIL @B@
                0 TRLR
                """));

        FamilyCircle circle = FamilyCircle.of(tree.getPerson("@C@"));

        assertTrue(circle.hasParents());
        assertNull(circle.father());
        assertEquals(tree.getPerson("@M@"), circle.mother());
        assertEquals(tree.getPerson("@B@"), circle.olderSibling());
        assertEquals(tree.getPerson("@D@"), circle.youngerSibling());
        assertEquals(1, circle.moreOlder());
        assertEquals(1, circle.moreYounger());

        FamilyCircle eldest = FamilyCircle.of(tree.getPerson("@A@"));
        assertNull(eldest.olderSibling());
        assertEquals(0, eldest.moreOlder());
        assertEquals(tree.getPerson("@B@"), eldest.youngerSibling());
        assertEquals(3, eldest.moreYounger());
    }
}
