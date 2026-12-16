package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.ui.format.EditText;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Baptism, first communion, confirmation, birth name as well as engagement, marriage and divorce. */
class PersonEventsTest {

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
    }

    @Test
    void churchEventsAreWrittenReadAndRemoved() {
        Person lena = tree.getPerson("@I11@");
        PersonData data = PersonData.of(lena).withChurchEvents(
                new Event("23 APR 2006", "Ulm"), new Event("MAY 2015", null), new Event(null, "Ulm"));

        assertTrue(tree.updatePerson(lena, data));

        assertEquals(new Event("23 APR 2006", "Ulm"), lena.getBaptism());
        assertEquals("MAY 2015", lena.getFirstCommunion().date());
        assertEquals("Ulm", lena.getConfirmation().place());
        assertEquals("23 APR 2006", lena.getNode().child("BAPM").orElseThrow().childValue("DATE"));
        assertTrue(lena.getNode().child("FCOM").isPresent());
        assertTrue(lena.getNode().child("CONF").isPresent());
        assertEquals(data, PersonData.of(lena));

        tree.updatePerson(lena, PersonData.of(lena).withChurchEvents(null, null, null));
        assertNull(lena.getBaptism());
        assertTrue(lena.getNode().child("BAPM").isEmpty());
        assertTrue(lena.getNode().child("FCOM").isEmpty());
        assertTrue(lena.getNode().child("CONF").isEmpty());
    }

    @Test
    void christeningFromOtherProgramsIsReadAndKept() throws Exception {
        FamilyTree other = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Anna /Müller/
                1 CHR
                2 DATE 1 MAY 1950
                0 TRLR
                """));
        Person anna = other.getPerson("@I1@");
        assertEquals("1 MAY 1950", anna.getBaptism().date());

        other.updatePerson(anna, PersonData.of(anna).withChurchEvents(new Event("2 MAY 1950", null), null, null));

        assertEquals("2 MAY 1950", anna.getNode().child("CHR").orElseThrow().childValue("DATE"));
        assertTrue(anna.getNode().child("BAPM").isEmpty());
    }

    @Test
    void birthNameIsSecondNameWithTypeBirth() {
        Person ingrid = tree.getPerson("@I4@"); // Ingrid Weber
        tree.updatePerson(ingrid, PersonData.of(ingrid).withBirthSurname("Schulz"));

        assertEquals("Schulz", ingrid.getBirthSurname());
        List<GedcomNode> names = ingrid.getNode().children("NAME");
        assertEquals(2, names.size());
        assertEquals("Ingrid /Weber/", names.get(0).getValue());
        assertEquals("Ingrid /Schulz/", names.get(1).getValue());
        assertEquals("birth", names.get(1).childValue("TYPE"));
        assertEquals("Schulz", names.get(1).childValue("SURN"));
        // right after the main name
        assertEquals(ingrid.getNode().getChildren().indexOf(names.get(0)) + 1,
                ingrid.getNode().getChildren().indexOf(names.get(1)));

        tree.undo();
        assertNull(ingrid.getBirthSurname());
        assertEquals(1, ingrid.getNode().children("NAME").size());
        tree.redo();
        assertEquals("Schulz", ingrid.getBirthSurname());

        // same as the surname = no differing birth name
        tree.updatePerson(ingrid, PersonData.of(ingrid).withBirthSurname("Weber"));
        assertNull(ingrid.getBirthSurname());
        assertEquals(1, ingrid.getNode().children("NAME").size());
    }

    @Test
    void maidenNameFromOtherProgramsIsRead() throws Exception {
        FamilyTree other = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Anna /Müller/
                1 NAME Anna /Schmidt/
                2 TYPE maiden
                0 TRLR
                """));
        assertEquals("Schmidt", other.getPerson("@I1@").getBirthSurname());
    }

    @Test
    void partnershipEventsAreWrittenToTheFamilyAndUndoable() {
        Person karl = tree.getPerson("@I3@");
        Person ingrid = tree.getPerson("@I4@");
        Family family = tree.getFamily("@F2@");
        assertEquals("26 AUG 1972", family.getMarriage().date());
        assertFalse(family.isDivorced());

        PersonData.Partnership changed = new PersonData.Partnership("@F2@",
                new Event("DEC 1971", "Ulm"), new Event("26 AUG 1972", "Ulm"), true, new Event("1990", null));
        assertTrue(tree.updatePerson(karl, PersonData.of(karl).withPartnerships(List.of(changed))));

        assertEquals(new Event("DEC 1971", "Ulm"), family.getEngagement());
        assertEquals("Ulm", family.getMarriage().place());
        assertTrue(family.isDivorced());
        assertEquals("1990", family.getDivorce().date());
        assertEquals(changed, PersonData.of(ingrid).partnerships().get(0)); // applies to the partner as well

        tree.undo();
        assertNull(family.getEngagement());
        assertFalse(family.isDivorced());
        assertEquals("Ulm, Baden-Württemberg, Deutschland", family.getMarriage().place());
    }

    @Test
    void divorceWithoutDetailsIsMarkedWithY() {
        Person karl = tree.getPerson("@I3@");
        PersonData.Partnership original = PersonData.of(karl).partnerships().get(0);
        PersonData.Partnership divorced = new PersonData.Partnership(original.familyId(),
                original.engagement(), original.marriage(), true, null);

        tree.updatePerson(karl, PersonData.of(karl).withPartnerships(List.of(divorced)));

        GedcomNode div = tree.getFamily("@F2@").getNode().child("DIV").orElseThrow();
        assertEquals("Y", div.getValue());
        assertTrue(tree.getFamily("@F2@").isDivorced());

        tree.updatePerson(karl, PersonData.of(karl).withPartnerships(List.of(original)));
        assertTrue(tree.getFamily("@F2@").getNode().child("DIV").isEmpty());
    }

    @Test
    void educationIsWrittenReadAndRemoved() throws Exception {
        FamilyTree other = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Lena /Müller/
                1 EDUC Grundschule
                2 DATE FROM 2012 TO 2016
                2 SOUR @S1@
                0 TRLR
                """));
        Person lena = other.getPerson("@I1@");
        assertEquals(List.of(new Activity("Grundschule", null, "FROM 2012 TO 2016", null)), lena.getEducation());

        List<Activity> entries = List.of(
                new Activity("Grundschule", "Eichendorffschule", "FROM 2012 TO 2016", "Ulm"),
                new Activity("Gymnasium", "Goethe-Gymnasium", "FROM 2016", "Ulm"),
                new Activity(null, null, null, null)); // empty: not saved
        other.updatePerson(lena, PersonData.of(lena).withEducation(entries));

        assertEquals(entries.subList(0, 2), lena.getEducation());
        List<GedcomNode> educ = lena.getNode().children("EDUC");
        assertEquals("Eichendorffschule", educ.get(0).childValue("AGNC"));
        assertEquals("@S1@", educ.get(0).childValue("SOUR")); // source is kept

        // without education data (older constructors): stays unchanged
        PersonData old = PersonData.of(lena);
        other.updatePerson(lena, new PersonData(old.givenName(), old.surname(), old.sex(), old.birthDate(),
                old.birthPlace(), old.deceased(), old.deathDate(), old.deathPlace(), "Schülerin", old.notes(),
                old.noChildren(), old.noSiblings()));
        assertEquals(2, lena.getEducation().size());

        other.updatePerson(lena, PersonData.of(lena).withEducation(List.of()));
        assertTrue(lena.getEducation().isEmpty());
        assertTrue(lena.getNode().children("EDUC").isEmpty());
    }

    @Test
    void severalOccupationsAreStoredAsOccuLines() {
        Person karl = tree.getPerson("@I3@");
        List<Activity> jobs = List.of(
                new Activity("Schreinerlehrling", "Schreinerei Huber", "FROM 1963 TO 1966", "Ulm, Deutschland"),
                new Activity("Schreinermeister", null, "FROM 1975", "Ulm, Deutschland"));

        tree.updatePerson(karl, PersonData.of(karl).withOccupations(jobs));

        assertEquals(jobs, karl.getOccupations());
        assertEquals("Schreinerlehrling", karl.getOccupation());
        List<GedcomNode> occu = karl.getNode().children("OCCU");
        assertEquals(2, occu.size());
        assertEquals("Schreinerei Huber", occu.get(0).childValue("AGNC"));
        assertEquals(PersonData.of(karl), PersonData.of(karl).withOccupations(karl.getOccupations()));

        tree.updatePerson(karl, PersonData.of(karl).withOccupations(List.of()));
        assertTrue(karl.getOccupations().isEmpty());
        assertNull(karl.getOccupation());
    }

    @Test
    void placeCoordinatesAreStoredForAllEventsWithThatPlaceAndDroppedWhenThePlaceChanges() throws Exception {
        FamilyTree other = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Lena /Müller/
                1 BIRT
                2 PLAC Ulm, Deutschland
                1 FAMS @F1@
                0 @I2@ INDI
                1 NAME Paul /Müller/
                1 DEAT
                2 PLAC Ulm, Deutschland
                1 FAMS @F1@
                0 @F1@ FAM
                1 HUSB @I2@
                1 WIFE @I1@
                1 MARR
                2 PLAC Ulm, Deutschland
                0 TRLR
                """));
        Person lena = other.getPerson("@I1@");
        Person paul = other.getPerson("@I2@");

        assertTrue(other.setPlaceCoordinates("Ulm, Deutschland", 48.39841, 9.99155));

        assertEquals(48.39841, lena.getBirth().latitude(), 1e-9);
        assertEquals(9.99155, lena.getBirth().longitude(), 1e-9);
        assertTrue(paul.getDeath().hasCoordinates());
        assertTrue(other.getFamily("@F1@").getMarriage().hasCoordinates());
        GedcomNode map = lena.getNode().child("BIRT").orElseThrow().child("PLAC").orElseThrow()
                .child("MAP").orElseThrow();
        assertEquals("N48.39841", map.childValue("LATI"));
        assertEquals("E9.99155", map.childValue("LONG"));
        assertFalse(other.setPlaceCoordinates("Ulm, Deutschland", 1, 1)); // already present

        other.undo();
        assertFalse(lena.getBirth().hasCoordinates());
        assertFalse(other.getFamily("@F1@").getMarriage().hasCoordinates());
        other.redo();
        assertTrue(lena.getBirth().hasCoordinates());

        // same place keeps its coordinates, another place loses them, no place removes PLAC
        other.updatePerson(lena, PersonData.of(lena));
        assertTrue(lena.getBirth().hasCoordinates());
        PersonData d = PersonData.of(lena);
        other.updatePerson(lena, new PersonData(d.givenName(), d.surname(), d.sex(), d.birthDate(), "Neu-Ulm, Deutschland",
                d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), d.noChildren(), d.noSiblings(),
                d.nameDay(), d.birthSurname(), d.baptism(), d.firstCommunion(), d.confirmation(), d.partnerships(),
                d.education(), d.occupations()));
        assertEquals("Neu-Ulm, Deutschland", lena.getBirth().place());
        assertFalse(lena.getBirth().hasCoordinates());
        PersonData e = PersonData.of(paul);
        other.updatePerson(paul, new PersonData(e.givenName(), e.surname(), e.sex(), e.birthDate(), e.birthPlace(),
                e.deceased(), e.deathDate(), null, e.occupation(), e.notes(), e.noChildren(), e.noSiblings(),
                e.nameDay(), e.birthSurname(), e.baptism(), e.firstCommunion(), e.confirmation(), e.partnerships(),
                e.education(), e.occupations()));
        assertTrue(paul.getNode().child("DEAT").orElseThrow().child("PLAC").isEmpty());
    }

    @Test
    void coordinatesOfSeveralPlacesAreOneUndoStep() throws Exception {
        FamilyTree other = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Lena /Müller/
                1 BIRT
                2 PLAC Ulm, Deutschland
                0 @I2@ INDI
                1 NAME Paul /Müller/
                1 BIRT
                2 PLAC Krakau, Polen
                0 TRLR
                """));
        assertTrue(other.setPlaceCoordinates(java.util.Map.of(
                "Ulm, Deutschland", new Coordinates(48.39841, 9.99155),
                "Krakau, Polen", new Coordinates(50.06143, 19.93658))));
        assertEquals("Koordinaten für 2 Orte", EditText.of(other.getUndoDescription()));
        assertTrue(other.getPerson("@I1@").getBirth().hasCoordinates());
        assertEquals(50.06143, other.getPerson("@I2@").getBirth().latitude(), 1e-9);

        other.undo();
        assertFalse(other.getPerson("@I1@").getBirth().hasCoordinates());
        assertFalse(other.getPerson("@I2@").getBirth().hasCoordinates());
    }
}
