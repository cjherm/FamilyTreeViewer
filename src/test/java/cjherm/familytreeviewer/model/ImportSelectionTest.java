package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which records and media come along with the persons chosen for an import, and the groups of relatives. */
class ImportSelectionTest {

    private static final String RECORDS = """
            0 HEAD
            0 @I1@ INDI
            1 NAME Father /A/
            1 FAMS @F1@
            1 NOTE @N1@
            0 @I2@ INDI
            1 NAME Mother /B/
            1 FAMS @F1@
            1 NOTE @N2@
            0 @I3@ INDI
            1 NAME Child /A/
            1 FAMC @F1@
            1 FAMS @F2@
            1 ASSO @I4@
            2 RELA Friend
            0 @I4@ INDI
            1 NAME Partner /C/
            1 FAMS @F2@
            0 @I5@ INDI
            1 NAME Second /A/
            1 FAMC @F1@
            0 @F1@ FAM
            1 HUSB @I1@
            1 WIFE @I2@
            1 CHIL @I3@
            1 CHIL @I5@
            1 MARR
            2 DATE 1950
            0 @F2@ FAM
            1 HUSB @I4@
            1 WIFE @I3@
            0 @N1@ NOTE Note of the father
            1 SOUR @S1@
            0 @N2@ NOTE Note of the mother
            0 @S1@ SOUR
            1 TITL Parish register
            1 REPO @R1@
            0 @R1@ REPO
            1 NAME Archive
            0 TRLR
            """;

    @TempDir
    Path dir;

    private List<GedcomNode> records() throws Exception {
        Path file = dir.resolve("records.ged");
        Files.writeString(file, RECORDS);
        return new GedcomParser().parse(file);
    }

    private ImportSelection select(String... persons) throws Exception {
        return ImportSelection.of(records(), new ChronicleData(), Set.of(persons));
    }

    private static Set<String> ids(ImportSelection selection) {
        return selection.records().stream().map(GedcomNode::getXref).collect(Collectors.toSet());
    }

    private static GedcomNode record(ImportSelection selection, String id) {
        return selection.records().stream().filter(r -> id.equals(r.getXref())).findFirst().orElseThrow();
    }

    @Test
    void everythingStaysAsItIs() throws Exception {
        List<GedcomNode> records = records();
        ChronicleData data = new ChronicleData();
        ImportSelection all = ImportSelection.of(records, data, null);
        assertEquals(records.subList(1, records.size() - 1), all.records(), "all but the header and trailer");
        assertSame(data, all.data());
        assertEquals(5, all.persons());
        assertEquals(2, all.families());
        assertEquals(0, all.lostLinks());
    }

    @Test
    void aFamilyWithTwoChosenMembersComesAlongWithoutTheOthers() throws Exception {
        ImportSelection selection = select("@I1@", "@I3@");
        assertEquals(Set.of("@I1@", "@I3@", "@F1@", "@N1@", "@S1@", "@R1@"), ids(selection));
        GedcomNode family = record(selection, "@F1@");
        assertEquals("@I1@", family.childValue("HUSB"));
        assertNull(family.childValue("WIFE"));
        assertEquals(List.of("@I3@"), family.children("CHIL").stream().map(GedcomNode::getValue).toList());
        assertEquals("1950", family.child("MARR").orElseThrow().childValue("DATE"));
        GedcomNode child = record(selection, "@I3@");
        assertEquals("@F1@", child.childValue("FAMC"));
        assertTrue(child.child("FAMS").isEmpty(), "the family with the partner is left out");
        assertTrue(child.child("ASSO").isEmpty(), "a pointer to a person left out goes with everything below it");
        // mother–father, mother–child, father–second child, child–partner
        assertEquals(4, selection.lostLinks());
    }

    @Test
    void siblingsStayTogetherWithoutTheirParents() throws Exception {
        ImportSelection selection = select("@I3@", "@I5@");
        assertEquals(2, record(selection, "@F1@").children("CHIL").size());
    }

    @Test
    void aFamilyWithOneChosenPersonNeedsAPartnerAndDataOfItsOwn() throws Exception {
        assertTrue(ids(select("@I2@")).contains("@F1@"), "partner, with a marriage");
        assertEquals(Set.of("@I5@"), ids(select("@I5@")), "only a child");
        assertEquals(Set.of("@I4@"), ids(select("@I4@")), "partner, but nothing known about the family");
    }

    @Test
    void theOtherChronicleIsNotChanged() throws Exception {
        List<GedcomNode> records = records();
        String before = records.stream().map(ImportSelectionTest::text).collect(Collectors.joining());
        ImportSelection.of(records, new ChronicleData(), Set.of("@I3@"));
        assertEquals(before, records.stream().map(ImportSelectionTest::text).collect(Collectors.joining()));
    }

    private static String text(GedcomNode node) {
        return node + "\n" + node.getChildren().stream().map(ImportSelectionTest::text).collect(Collectors.joining());
    }

    @Test
    void onlyMediaOfChosenPersonsComeAlong() throws Exception {
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("both.jpg", "Both",
                List.of(new MediaTag("@I1@", 0.2, 0.2), new MediaTag("@I2@", 0.8, 0.2))));
        data.addMediaItem(new MediaItem("mother.jpg", "Mother", List.of(MediaTag.withoutPosition("@I2@"))));
        data.addMediaItem(new MediaItem("house.jpg", "House", List.of()));
        data.setPortrait(new Portrait("@I1@", "both.jpg", 0.2, 0.2, 0.3));
        data.setPortrait(new Portrait("@I2@", "both.jpg", 0.8, 0.2, 0.3));

        ImportSelection selection = ImportSelection.of(records(), data, Set.of("@I1@"));
        assertEquals(1, selection.media());
        MediaItem both = selection.data().getMediaItem("both.jpg");
        assertEquals(List.of("@I1@"), both.tags().stream().map(MediaTag::personId).toList());
        assertEquals(1, selection.data().getPortraits().size());
        assertEquals(3, data.getMediaItems().size());
        assertEquals(2, data.getMediaItem("both.jpg").tags().size(), "the other chronicle is not changed");
    }

    @Test
    void groupsOfRelatives() throws Exception {
        FamilyTree tree = FamilyTree.load(TestData.SAMPLE);
        // Lena (I11): Thomas (I7) and Julia (I10); Karl (I3) and Ingrid (I4); Heinrich (I1) and Anna (I2)
        assertEquals(Set.of("@I11@", "@I7@", "@I10@", "@I3@", "@I4@", "@I1@", "@I2@"),
                ids(Relatives.ancestors(tree.getPerson("@I11@"))));
        assertEquals(Set.of("@I3@", "@I4@", "@I7@", "@I8@", "@I10@", "@I11@"),
                ids(Relatives.descendants(tree.getPerson("@I3@"))));
        // Sabine's branch: everybody, also the partners who married in
        assertEquals(tree.getPersons().size(), Relatives.branch(tree.getPerson("@I8@")).size());
        assertFalse(Relatives.branch(tree.getPerson("@I6@")).contains(tree.getPerson("@I1@")),
                "the family of a partner does not belong to the branch");
    }

    private static Set<String> ids(Set<Person> persons) {
        return persons.stream().map(Person::getId).collect(Collectors.toSet());
    }
}
