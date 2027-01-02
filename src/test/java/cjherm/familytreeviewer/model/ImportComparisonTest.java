package cjherm.familytreeviewer.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.model.ImportComparison.Difference;
import cjherm.familytreeviewer.model.ImportComparison.Fact;
import cjherm.familytreeviewer.model.ImportComparison.Part;
import cjherm.familytreeviewer.model.ImportComparison.Resolution;
import cjherm.familytreeviewer.model.ImportComparison.Status;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Recognising persons who are already here, and merging what another chronicle knows about them. */
class ImportComparisonTest {

    /** Heinrich (I1) and Anna (I2), their son Karl (I3). */
    private static final String FAMILY = """
            0 @I1@ INDI
            1 NAME Heinrich /Müller/
            1 SEX M
            1 BIRT
            2 DATE 14 MAR 1920
            2 PLAC Stuttgart
            1 OCCU Joiner
            1 FAMS @F1@
            0 @I2@ INDI
            1 NAME Anna /Müller/
            1 NAME Anna /Schmidt/
            2 TYPE birth
            1 SEX F
            1 FAMS @F1@
            0 @I3@ INDI
            1 NAME Karl /Müller/
            1 BIRT
            2 DATE 1948
            1 FAMC @F1@
            0 @F1@ FAM
            1 HUSB @I1@
            1 WIFE @I2@
            1 CHIL @I3@
            1 MARR
            2 DATE 1946
            """;

    @TempDir
    Path dir;

    private List<GedcomNode> records(String text) throws Exception {
        Path file = dir.resolve("records.ged");
        Files.writeString(file, "0 HEAD\n" + text + "0 TRLR\n");
        return new GedcomParser().parse(file);
    }

    private FamilyTree tree(String text) throws Exception {
        return FamilyTree.of(records(text));
    }

    private ImportComparison compare(FamilyTree own, String other) throws Exception {
        return ImportComparison.of(own, records(other), new ChronicleData());
    }

    private static Status status(ImportComparison comparison, String id) {
        return comparison.status(comparison.other().getPerson(id));
    }

    private static FamilyTree.Imported importAll(FamilyTree own, ImportComparison comparison, Difference... imported) {
        return importWith(own, comparison, Stream.of(imported).map(Resolution::imported).toArray(Resolution[]::new));
    }

    private static FamilyTree.Imported importWith(FamilyTree own, ImportComparison comparison, Resolution... decisions) {
        return own.importChronicle("Other", comparison.select(null, List.of(decisions)), Map.of());
    }

    private static Difference difference(ImportComparison comparison, String id, Fact fact, Part part) {
        return comparison.differences(comparison.other().getPerson(id)).stream()
                .filter(d -> d.fact() == fact && d.part() == part).findFirst().orElseThrow();
    }

    private static String text(FamilyTree tree) {
        return tree.getRecords().stream().map(ImportComparisonTest::text).collect(Collectors.joining());
    }

    private static String text(GedcomNode node) {
        return node + "\n" + node.getChildren().stream().map(ImportComparisonTest::text).collect(Collectors.joining());
    }

    private static Person named(FamilyTree tree, String givenName) {
        List<Person> found = tree.getPersons().stream().filter(p -> p.getGivenName().equals(givenName)).toList();
        assertEquals(1, found.size(), givenName);
        return found.get(0);
    }

    @Test
    void theSamePersonsAreAlreadyHereWithOtherIdentifiers() throws Exception {
        ImportComparison same = compare(tree(FAMILY), FAMILY.replace("@I", "@P").replace("@F1@", "@F7@"));
        for (Person person : same.other().getPersons()) {
            assertEquals(Status.PRESENT, same.status(person), person.getFullName());
        }
        assertTrue(same.select(null, Set.of()).isEmpty());
    }

    @Test
    void lessDataWithoutContradictionIsAlsoPresent() throws Exception {
        ImportComparison less = compare(tree(FAMILY), """
                0 @P1@ INDI
                1 NAME Heinrich /Müller/
                1 BIRT
                2 DATE 1920
                """);
        assertEquals(Status.PRESENT, status(less, "@P1@"));
    }

    @Test
    void onlyMissingDataIsAddedAsOneUndoStep() throws Exception {
        FamilyTree own = tree(FAMILY);
        String before = text(own);
        ImportComparison more = compare(own, FAMILY
                .replace("2 PLAC Stuttgart\n", "2 PLAC Stuttgart, Germany\n1 DEAT\n2 DATE 1995\n1 NOTE He sang.\n")
                .replace("1 OCCU Joiner", "1 OCCU Master joiner").replace("2 DATE 1948", "2 DATE 23 MAY 1948")
                .replace("2 DATE 1946", "2 DATE 1946\n2 PLAC Esslingen"));
        assertEquals(Status.PARTIAL, status(more, "@I1@"));
        assertEquals(Status.PARTIAL, status(more, "@I2@"), "the place of the marriage");
        assertEquals(Status.PARTIAL, status(more, "@I3@"), "the more precise date");

        FamilyTree.Imported imported = importAll(own, more);
        assertEquals(0, imported.persons());
        assertEquals(3, imported.merged());
        assertEquals(3, own.getPersons().size());
        assertEquals(1, own.getFamilies().size());
        Person heinrich = own.getPerson("@I1@");
        assertEquals("Stuttgart, Germany", heinrich.getBirth().place());
        assertEquals("14 MAR 1920", heinrich.getBirth().date());
        assertEquals("1995", heinrich.getDeath().date());
        assertEquals(List.of("He sang."), heinrich.getNotes());
        assertEquals(List.of("Joiner", "Master joiner"), heinrich.getOccupations().stream().map(Activity::name).toList());
        assertEquals("23 MAY 1948", own.getPerson("@I3@").getBirth().date());
        assertEquals("Esslingen", heinrich.getSpouseFamilies().get(0).getMarriage().place());

        String after = text(own);
        own.undo();
        assertEquals(before, text(own));
        assertNull(heinrich.getDeath());
        own.redo();
        assertEquals(after, text(own));
        assertEquals("1995", heinrich.getDeath().date());
    }

    @Test
    void anOwnLifeTextIsAddedButNeverReplaced() throws Exception {
        String withText = FAMILY.replace("1 OCCU Joiner", "1 OCCU Joiner\n1 _FTV_LIFETEXT He built ships.");
        FamilyTree own = tree(FAMILY);
        importAll(own, compare(own, withText));
        assertEquals("He built ships.", own.getPerson("@I1@").getLifeText());

        ImportComparison other = compare(own, withText.replace("ships", "houses"));
        assertEquals(Status.PRESENT, status(other, "@I1@"));
        importAll(own, other);
        assertEquals("He built ships.", own.getPerson("@I1@").getLifeText());
    }

    @Test
    void importingAgainAddsNothing() throws Exception {
        FamilyTree own = tree(FAMILY);
        String other = FAMILY.replace("1 OCCU Joiner", """
                1 OCCU Mayor
                1 NOTE @N1@
                1 SOUR @S1@
                1 EVEN Medal
                2 DATE 1970""") + "0 @N1@ NOTE Shared note\n0 @S1@ SOUR\n1 TITL Register\n";
        importAll(own, compare(own, other));
        String once = text(own);
        ImportComparison again = compare(own, other);
        assertEquals(Status.PRESENT, status(again, "@I1@"));
        assertTrue(again.select(null, Set.of()).isEmpty());
        assertEquals(once, text(own));
    }

    @Test
    void contradictionsKeepTheOwnValueUnlessTheImportedOneIsRight() throws Exception {
        String other = FAMILY.replace("2 PLAC Stuttgart", "2 PLAC Ulm").replace("2 DATE 1946", "2 DATE 1947")
                .replace("1 OCCU Joiner", "1 DEAT\n2 DATE 1995");
        FamilyTree own = tree(FAMILY);
        ImportComparison conflict = compare(own, other);
        assertEquals(Status.CONFLICT, status(conflict, "@I1@"));
        assertEquals(Status.CONFLICT, status(conflict, "@I2@"));
        assertEquals(Status.PRESENT, status(conflict, "@I3@"));

        Map<Person, List<Difference>> open = conflict.undecided(null);
        assertEquals(1, open.size(), "the marriage is asked only once, not for both partners");
        List<Difference> differences = open.values().iterator().next();
        assertEquals(List.of(Fact.BIRTH, Fact.MARRIAGE), differences.stream().map(Difference::fact).toList());
        assertEquals(Part.PLACE, differences.get(0).part());
        assertEquals("Stuttgart", differences.get(0).own());
        assertEquals("Ulm", differences.get(0).other());
        assertEquals("Anna Müller", differences.get(1).partner());

        importAll(own, conflict);
        assertEquals("Stuttgart", own.getPerson("@I1@").getBirth().place());
        assertEquals("1946", own.getFamily("@F1@").getMarriage().date());
        assertEquals("1995", own.getPerson("@I1@").getDeath().date(), "what does not contradict is added");
        own.undo();

        importAll(own, compare(own, other), differences.toArray(Difference[]::new));
        assertEquals("Ulm", own.getPerson("@I1@").getBirth().place());
        assertEquals("1947", own.getFamily("@F1@").getMarriage().date());
        assertEquals("14 MAR 1920", own.getPerson("@I1@").getBirth().date());
    }

    @Test
    void theMarriageIsAskedWithThePartnerWhoHasOtherConflicts() throws Exception {
        // Heinrich comes first in the file, but only Anna has a conflict of her own
        ImportComparison conflict = compare(tree(FAMILY.replace("1 SEX F", "1 SEX F\n1 DEAT\n2 DATE 2008")),
                FAMILY.replace("1 SEX F", "1 SEX F\n1 DEAT\n2 DATE 2009").replace("2 DATE 1946", "2 DATE 1947"));
        Map<Person, List<Difference>> open = conflict.undecided(null);
        assertEquals(List.of("@I2@"), open.keySet().stream().map(Person::getId).toList());
        assertEquals(List.of(Fact.DEATH, Fact.MARRIAGE),
                open.values().iterator().next().stream().map(Difference::fact).toList());
    }

    @Test
    void anEnteredValueOrNoneCanBeChosen() throws Exception {
        FamilyTree own = tree(FAMILY.replace("2 PLAC Stuttgart", "2 PLAC Stuttgart\n3 MAP\n4 LATI N48.7\n4 LONG E9.1"));
        String before = text(own);
        String other = FAMILY.replace("2 PLAC Stuttgart", "2 PLAC Ulm")
                .replace("14 MAR 1920", "15 MAR 1920").replace("2 DATE 1946", "2 DATE 1947");
        ImportComparison conflict = compare(own, other);
        Difference date = difference(conflict, "@I1@", Fact.BIRTH, Part.DATE);
        Difference place = difference(conflict, "@I1@", Fact.BIRTH, Part.PLACE);
        Difference marriage = difference(conflict, "@I1@", Fact.MARRIAGE, Part.DATE);
        importWith(own, conflict, Resolution.other(date, "16 MAR 1920"), Resolution.other(place, "Aalen"),
                Resolution.none(marriage));
        Person heinrich = own.getPerson("@I1@");
        assertEquals(new Event("16 MAR 1920", "Aalen"), heinrich.getBirth(), "without the old coordinates");
        assertNotNull(own.getFamily("@F1@").getMarriage(), "still married, only without a date");
        assertNull(own.getFamily("@F1@").getMarriage().date());
        own.undo();
        assertEquals(before, text(own));

        importWith(own, compare(own, other), Resolution.none(date), Resolution.none(place));
        assertNull(heinrich.getBirth(), "nothing is left of the event");
        own.undo();
        assertEquals(before, text(own));
        importWith(own, compare(own, other), Resolution.none(date));
        assertEquals("Stuttgart", heinrich.getBirth().place());
        assertTrue(heinrich.getBirth().hasCoordinates());
    }

    @Test
    void namesAndSexCanBeEnteredOrLeftEmpty() throws Exception {
        FamilyTree own = tree(FAMILY);
        String other = FAMILY.replace("1 NAME Anna /Müller/", "1 NAME Anna /Weber/").replace("1 SEX F", "1 SEX M");
        ImportComparison conflict = compare(own, other);
        Difference name = difference(conflict, "@I2@", Fact.NAME, Part.VALUE);
        Difference sex = difference(conflict, "@I2@", Fact.SEX, Part.VALUE);
        importWith(own, conflict, Resolution.other(name, "Anna Maria /Bauer/"), Resolution.none(sex));
        Person anna = own.getPerson("@I2@");
        assertEquals("Anna Maria", anna.getGivenName());
        assertEquals("Bauer", anna.getSurname());
        assertEquals("Schmidt", anna.getBirthSurname());
        assertEquals(Sex.UNKNOWN, anna.getSex());
        own.undo();
        importWith(own, compare(own, other), Resolution.none(name));
        assertEquals("", anna.getFullName());
        assertEquals("Schmidt", anna.getBirthSurname());
        own.undo();

        String spelling = FAMILY.replace("1 NAME Anna /Schmidt/", "1 NAME Anna /Schmitt/");
        ImportComparison birthName = compare(own, spelling);
        Difference born = difference(birthName, "@I2@", Fact.BIRTH_NAME, Part.VALUE);
        importWith(own, birthName, Resolution.other(born, "Schmid"));
        assertEquals("Schmid", anna.getBirthSurname());
        assertEquals("Müller", anna.getSurname());
        own.undo();
        importWith(own, compare(own, spelling), Resolution.none(born));
        assertNull(anna.getBirthSurname());
        assertEquals("Müller", anna.getSurname());
    }

    @Test
    void noParentsCanBeChosen() throws Exception {
        FamilyTree own = tree(FAMILY);
        ImportComparison other = compare(own, OTTO);
        importWith(own, other, Resolution.none(difference(other, "@P1@", Fact.PARENTS, Part.VALUE)));
        assertTrue(own.getPerson("@I3@").getParentFamilies().isEmpty());
        assertTrue(named(own, "Otto").getChildren().isEmpty());
        own.undo();
        assertEquals(1, own.getPerson("@I3@").getParentFamilies().size());
    }

    @Test
    void aReplacedPlaceLosesItsCoordinatesAMorePreciseOneKeepsThem() throws Exception {
        String map = "2 PLAC Stuttgart\n3 MAP\n4 LATI N48.7\n4 LONG E9.1";
        FamilyTree own = tree(FAMILY.replace("2 PLAC Stuttgart", map));
        ImportComparison ulm = compare(own, FAMILY.replace("2 PLAC Stuttgart", "2 PLAC Ulm"));
        importAll(own, ulm, ulm.differences(ulm.other().getPerson("@I1@")).toArray(Difference[]::new));
        assertEquals("Ulm", own.getPerson("@I1@").getBirth().place());
        assertFalse(own.getPerson("@I1@").getBirth().hasCoordinates());
        own.undo();
        importAll(own, compare(own, FAMILY.replace("2 PLAC Stuttgart", "2 PLAC Stuttgart, Germany")));
        assertEquals("Stuttgart, Germany", own.getPerson("@I1@").getBirth().place());
        assertTrue(own.getPerson("@I1@").getBirth().hasCoordinates());
    }

    @Test
    void aNewGrandchildIsLinkedWithThePersonsHere() throws Exception {
        FamilyTree own = tree(FAMILY.replace("1 NAME Karl /Müller/", "1 NAME Karl /Müller/\n1 NCHI 0"));
        ImportComparison more = compare(own, FAMILY.replace("1 FAMC @F1@", "1 FAMC @F1@\n1 FAMS @F2@") + """
                0 @I4@ INDI
                1 NAME Paul /Müller/
                1 FAMC @F2@
                0 @F2@ FAM
                1 HUSB @I3@
                1 CHIL @I4@
                """);
        ImportSelection onlyPaul = more.select(Set.of("@I4@"), Set.of());
        assertEquals(0, onlyPaul.lostLinks());
        FamilyTree.Imported imported = own.importChronicle("Other", onlyPaul, Map.of());
        assertEquals(1, imported.persons());
        Person karl = own.getPerson("@I3@");
        Person paul = named(own, "Paul");
        assertSame(paul, imported.first());
        assertEquals(List.of(paul), karl.getChildren());
        assertFalse(karl.hasNoChildrenFlag(), "no longer true");
        own.undo();
        assertTrue(karl.hasNoChildrenFlag());
        assertTrue(karl.getChildren().isEmpty());
        own.redo();
        assertEquals(List.of(paul), karl.getChildren());
    }

    @Test
    void aNewSiblingJoinsTheFamilyThatIsAlreadyHere() throws Exception {
        FamilyTree own = tree(FAMILY);
        importAll(own, compare(own, FAMILY.replace("1 CHIL @I3@", "1 CHIL @I3@\n1 CHIL @I9@") + """
                0 @I9@ INDI
                1 NAME Eva /Müller/
                1 FAMC @F1@
                """));
        assertEquals(1, own.getFamilies().size());
        assertEquals(List.of(named(own, "Eva")), own.getPerson("@I3@").getSiblings());
        assertEquals(1, own.getPerson("@I1@").getSpouseFamilies().size());
    }

    @Test
    void grandfatherAndGrandsonOfTheSameNameAreNotMixedUp() throws Exception {
        ImportComparison grandson = compare(tree(FAMILY), """
                0 @P1@ INDI
                1 NAME Heinrich /Müller/
                1 BIRT
                2 DATE 1975
                """);
        assertEquals(Status.NEW, status(grandson, "@P1@"));
        ImportComparison unknown = compare(tree(FAMILY), "0 @P1@ INDI\n1 NAME Heinrich /Müller/\n");
        assertEquals(Status.NEW, status(unknown, "@P1@"), "the name alone is not enough");
    }

    @Test
    void aChildNamedAfterADeadSiblingIsAnotherPerson() throws Exception {
        ImportComparison later = compare(tree(FAMILY), FAMILY.replace("2 DATE 1948", "2 DATE 1952"));
        assertEquals(Status.NEW, status(later, "@I3@"));
        ImportComparison typo = compare(tree(FAMILY.replace("2 DATE 1948", "2 DATE 23 MAY 1948")),
                FAMILY.replace("2 DATE 1948", "2 DATE 25 MAY 1948"));
        assertEquals(Status.CONFLICT, status(typo, "@I3@"), "two days apart: the same child");
    }

    @Test
    void severalCandidatesCountAsNew() throws Exception {
        String twice = "0 @I1@ INDI\n1 NAME Jan /Nowak/\n1 BIRT\n2 DATE 1900\n"
                + "0 @I2@ INDI\n1 NAME Jan /Nowak/\n1 BIRT\n2 DATE 3 MAR 1900\n";
        ImportComparison jan = compare(tree(twice), "0 @P1@ INDI\n1 NAME Jan /Nowak/\n1 BIRT\n2 DATE 3 MAR 1900\n");
        assertEquals(Status.NEW, status(jan, "@P1@"));
    }

    @Test
    void aWomanUnderHerBirthNameIsRecognised() throws Exception {
        String here = "0 @I1@ INDI\n1 NAME Anna /Müller/\n1 NAME Anna /Schmidt/\n2 TYPE birth\n1 BIRT\n2 DATE 1923\n";
        String there = "0 @P1@ INDI\n1 NAME Anna /Schmidt/\n1 BIRT\n2 DATE 1923\n";
        assertEquals(Status.PRESENT, status(compare(tree(here), there), "@P1@"));

        FamilyTree own = tree(there);
        ImportComparison married = compare(own, here);
        List<Difference> name = married.differences(married.other().getPerson("@I1@"));
        assertEquals(List.of(Fact.NAME), name.stream().map(Difference::fact).toList());
        importAll(own, married, name.get(0));
        assertEquals("Müller", own.getPerson("@P1@").getSurname());
        assertEquals("Schmidt", own.getPerson("@P1@").getBirthSurname());
    }

    @Test
    void inACopyOfTheSameChronicleTheIdentifierCounts() throws Exception {
        String copy = "0 @I1@ INDI\n1 NAME Jan /Nowak/\n";
        List<GedcomNode> mine = records(copy);
        mine.get(0).addChild("_FTV_ID", "abc");
        List<GedcomNode> theirs = records(copy + "1 BIRT\n2 DATE 1900\n");
        theirs.get(0).addChild("_FTV_ID", "abc");
        ImportComparison same = ImportComparison.of(FamilyTree.of(mine), theirs, new ChronicleData());
        assertEquals(Status.PARTIAL, status(same, "@I1@"));
    }

    @Test
    void differentPersonsAreAddedAsNewOnes() throws Exception {
        FamilyTree own = tree(FAMILY);
        ImportComparison conflict = compare(own, FAMILY.replace("2 PLAC Stuttgart", "2 PLAC Ulm"));
        FamilyTree.Imported imported = importAll(own, conflict.withNewPersons(Set.of("@I1@")));
        assertEquals(1, imported.persons());
        assertNotSame(own.getPerson("@I1@"), imported.first());
        assertEquals("Ulm", imported.first().getBirth().place());
        assertEquals("Stuttgart", own.getPerson("@I1@").getBirth().place());
        assertEquals(1, own.getPerson("@I3@").getParentFamilies().size(), "the child keeps its parents");
        assertSame(own.getPerson("@I1@"), own.getPerson("@I3@").getParentFamilies().get(0).getHusband());
    }

    @Test
    void otherParentsAreAConflict() throws Exception {
        FamilyTree own = tree(FAMILY);
        ImportComparison other = compare(own, OTTO);
        List<Difference> open = other.differences(other.other().getPerson("@P1@"));
        assertEquals(List.of(Fact.PARENTS), open.stream().map(Difference::fact).toList());
        assertEquals("Heinrich Müller, Anna Müller", open.get(0).own());
        assertEquals("Otto Müller", open.get(0).other());

        importAll(own, other);
        assertEquals(own.getPerson("@I1@"), own.getPerson("@I3@").getParentFamilies().get(0).getHusband());
        assertTrue(named(own, "Otto").getChildren().isEmpty());
        own.undo();
        importAll(own, compare(own, OTTO), open.get(0));
        Person karl = own.getPerson("@I3@");
        assertEquals(List.of(named(own, "Otto")),
                karl.getParentFamilies().stream().map(Family::getHusband).toList());
        assertTrue(own.getPerson("@I1@").getChildren().isEmpty());
        own.undo();
        assertEquals(List.of(karl), own.getPerson("@I1@").getChildren());
    }

    private static final String OTTO = """
            0 @P1@ INDI
            1 NAME Karl /Müller/
            1 BIRT
            2 DATE 1948
            1 FAMC @F9@
            0 @P2@ INDI
            1 NAME Otto /Müller/
            1 FAMS @F9@
            0 @F9@ FAM
            1 HUSB @P2@
            1 CHIL @P1@
            """;

    @Test
    void photosReachPersonsAlreadyHereAndTheirPortraitStays() throws Exception {
        FamilyTree own = tree(FAMILY);
        own.editMedia(EditDescription.Media.added(1), d -> {
            d.addMediaItem(new MediaItem("own.jpg", "Own", List.of(new MediaTag("@I1@", 0.1, 0.1)), 5L, "same"));
            d.setPortrait(new Portrait("@I1@", "own.jpg", 0.1, 0.1, 0.2));
        });
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("copy.jpg", "Copy", List.of(new MediaTag("@I1@", 0.9, 0.9)), 5L, "same"));
        data.setPortrait(new Portrait("@I1@", "copy.jpg", 0.9, 0.9, 0.2));
        assertEquals(Status.PRESENT, status(ImportComparison.of(own, records(FAMILY), data), "@I1@"),
                "the same file under another name");

        data.addMediaItem(new MediaItem("new.jpg", "New",
                List.of(new MediaTag("@I1@", 0.5, 0.5), new MediaTag("@I3@", 0.7, 0.5)), 6L, "other"));
        data.setPortrait(new Portrait("@I3@", "new.jpg", 0.7, 0.5, 0.2));
        ImportComparison more = ImportComparison.of(own, records(FAMILY), data);
        assertEquals(Status.PARTIAL, status(more, "@I1@"));
        assertEquals(Status.PRESENT, status(more, "@I2@"));
        ImportSelection selection = more.select(null, Set.of());
        assertEquals(1, selection.media());
        own.importChronicle("Other", selection, selection.data().getMediaItems().stream()
                .collect(Collectors.toMap(MediaItem::file, Function.identity())));
        ChronicleData result = own.getChronicleData();
        assertEquals(2, result.getMediaItems().size());
        assertTrue(result.getMediaItem("new.jpg").shows("@I1@"));
        assertEquals("own.jpg", result.getPortrait("@I1@").file());
        assertNotNull(result.getPortrait("@I3@"));
        own.undo();
        assertEquals(1, own.getChronicleData().getMediaItems().size());
    }

    @Test
    void missingDetailsOfAPhotoAlreadyHereAreCompleted() throws Exception {
        FamilyTree own = tree(FAMILY);
        List<MediaTag> tags = List.of(new MediaTag("@I1@", 0.1, 0.1));
        own.editMedia(EditDescription.Media.added(2), d -> {
            d.addMediaItem(new MediaItem("own.jpg", "Own", tags, 5L, "same")
                    .withDetails(new MediaDetails(null, "Ulm", null)));
            d.addMediaItem(new MediaItem("nobody.jpg", null, List.of(), 6L, "nobody"));
        });
        ChronicleData data = new ChronicleData();
        Coordinates ulm = new Coordinates(48.4, 9.98);
        data.addMediaItem(new MediaItem("copy.jpg", "Copy", tags, 5L, "same")
                .withDetails(new MediaDetails("1946", "Ulm", "In the garden", ulm)));
        data.addMediaItem(new MediaItem("empty.jpg", null, List.of(), 6L, "nobody")
                .withDetails(new MediaDetails("1950", null, null)));
        ImportComparison comparison = ImportComparison.of(own, records(FAMILY), data);
        assertEquals(Status.PARTIAL, status(comparison, "@I1@"));
        assertEquals(Status.PRESENT, status(comparison, "@I2@"));

        Map<String, String> same = Map.of("copy.jpg", "own.jpg", "empty.jpg", "nobody.jpg");
        ImportSelection selection = comparison.select(null, Set.of());
        own.importChronicle("Other", selection, selection.data().getMediaItems().stream().collect(Collectors.toMap(
                MediaItem::file, i -> own.getChronicleData().getMediaItem(same.get(i.file())))));
        MediaItem completed = own.getChronicleData().getMediaItem("own.jpg");
        assertEquals("Own", completed.title());
        assertEquals(tags, completed.tags());
        assertEquals(new MediaDetails("1946", "Ulm", "In the garden", ulm), completed.details());
        assertEquals("1950", own.getChronicleData().getMediaItem("nobody.jpg").details().date());
        assertEquals(2, own.getChronicleData().getMediaItems().size());
        assertEquals(Status.PRESENT, status(ImportComparison.of(own, records(FAMILY), data), "@I1@"), "imported again");
        own.undo();
        assertNull(own.getChronicleData().getMediaItem("own.jpg").details().date());
    }

    @Test
    void ownDetailsOfAPhotoStay() throws Exception {
        FamilyTree own = tree(FAMILY);
        List<MediaTag> tags = List.of(new MediaTag("@I1@", 0.1, 0.1));
        MediaDetails mine = new MediaDetails("1947", "Berlin", null);
        own.editMedia(EditDescription.Media.added(1), d ->
                d.addMediaItem(new MediaItem("own.jpg", "Own", tags, 5L, "same").withDetails(mine)));
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("copy.jpg", "Copy", tags, 5L, "same")
                .withDetails(new MediaDetails("1946", "Ulm", null, new Coordinates(48.4, 9.98))));
        assertEquals(Status.PRESENT, status(ImportComparison.of(own, records(FAMILY), data), "@I1@"));
        assertEquals(mine, mine.completedBy(data.getMediaItem("copy.jpg").details()));
    }

    @Test
    void tagsFromAPhotoTurnedDifferentlyAreConverted() throws Exception {
        FamilyTree own = tree(FAMILY);
        own.editMedia(EditDescription.Media.added(1), d ->
                d.addMediaItem(new MediaItem("own.jpg", "Own", List.of(), 5L, "same", 1)));
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("copy.jpg", "Copy", List.of(new MediaTag("@I1@", 0.2, 0.1)), 5L, "same"));
        data.addMediaItem(new MediaItem("new.jpg", "New", List.of(new MediaTag("@I1@", 0.2, 0.1)), 6L, "other", 3));
        ImportSelection selection = ImportComparison.of(own, records(FAMILY), data).select(null, Set.of());
        own.importChronicle("Other", selection, selection.data().getMediaItems().stream().collect(Collectors.toMap(
                MediaItem::file, i -> i.file().equals("copy.jpg") ? own.getChronicleData().getMediaItem("own.jpg") : i)));
        MediaItem same = own.getChronicleData().getMediaItem("own.jpg");
        assertEquals(1, same.quarterTurns());
        assertEquals(new MediaTag("@I1@", 0.9, 0.2), same.tags().get(0));
        MediaItem added = own.getChronicleData().getMediaItem("new.jpg");
        assertEquals(3, added.quarterTurns());
        assertEquals(new MediaTag("@I1@", 0.2, 0.1), added.tags().get(0));
    }

    @Test
    void theSampleFamilyIsCompletelyRecognised() throws Exception {
        FamilyTree own = FamilyTree.load(TestData.SAMPLE);
        ImportComparison same = ImportComparison.of(own, new GedcomParser().parse(TestData.SAMPLE), new ChronicleData());
        for (Person person : same.other().getPersons()) {
            assertEquals(Status.PRESENT, same.status(person), person.getId());
        }
    }
}
