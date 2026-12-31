package cjherm.familytreeviewer.ui.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The generated text about a life; the tests run in German. */
class LifeTextTest {

    private static final String PARENTS = person("P1", "Jan /Berg/", "1 SEX M") + person("P2", "Ida /Berg/", "1 SEX F");

    @TempDir
    Path dir;

    private static String person(String id, String name, String... lines) {
        return "0 @" + id + "@ INDI\n1 NAME " + name + "\n" + (lines.length == 0 ? "" : String.join("\n", lines) + "\n");
    }

    private static String family(String id, String... lines) {
        return "0 @" + id + "@ FAM\n" + String.join("\n", lines) + "\n";
    }

    private String text(String id, String records) throws Exception {
        Path file = dir.resolve("life.ged");
        Files.writeString(file, "0 HEAD\n" + records + "0 TRLR\n");
        return LifeText.of(FamilyTree.load(file).getPerson("@" + id + "@"));
    }

    private static void assertContains(String text, String... parts) {
        for (String part : parts) {
            assertTrue(text.contains(part), "\"" + part + "\" in: " + text);
        }
    }

    @Test
    void birthWithSeasonPlaceAndPosition() throws Exception {
        String family = PARENTS + person("B", "Uwe /Berg/", "1 BIRT", "2 DATE 1952")
                + family("F", "1 HUSB @P1@", "1 WIFE @P2@", "1 CHIL @A@", "1 CHIL @B@");
        assertContains(text("A", person("A", "Eva /Berg/", "1 BIRT", "2 DATE 3 OCT 1950", "2 PLAC Ulm, Deutschland") + family),
                "im Herbst 1950 in Ulm als erstes Kind von Jan und Ida Berg", "Uwe");
        assertContains(text("A", person("A", "Eva /Berg/", "1 BIRT", "2 DATE 5 MAY 1952") + family),
                "im Frühling 1952 als Kind von"); // "1952" may be before or after May 1952
        assertContains(text("A", person("A", "Eva /Berg/") + family), "als Kind von Jan und Ida Berg");
    }

    @Test
    void imprecisePeriodsAndTheSouthernHemisphere() throws Exception {
        assertContains(text("A", person("A", "Eva", "1 BIRT", "2 DATE ABT MAY 1950")), "um 1950");
        assertContains(text("A", person("A", "Eva", "1 BIRT", "2 DATE BEF 1950")), "vor 1950");
        assertContains(text("A", person("A", "Eva", "1 BIRT", "2 DATE JAN 1950")), "im Winter 1950");
        assertContains(text("A", person("A", "Eva", "1 BIRT", "2 DATE 1950")), "im Jahr 1950");
        assertContains(text("A", person("A", "Eva", "1 BIRT", "2 DATE JAN 1950", "2 PLAC Sydney", "3 MAP",
                "4 LATI S33.8", "4 LONG E151.2")), "im Jahr 1950 in Sydney");
        assertEquals("", text("A", person("A", "Eva", "1 BIRT", "2 DATE unbekannt")));
    }

    @Test
    void education() throws Exception {
        assertContains(text("A", person("A", "Eva", "1 EDUC Gymnasium", "2 AGNC Schiller-Gymnasium", "1 EDUC Studium der Medizin",
                "2 AGNC Universität Ulm")), "tudierte Medizin an der Universität Ulm.");
        assertContains(text("A", person("A", "Eva", "1 EDUC Physik", "2 AGNC Technische Universität München")),
                "tudierte Physik an der Technischen Universität München.");
        assertContains(text("A", person("A", "Eva", "1 EDUC Gymnasium", "2 AGNC Schiller-Gymnasium")), "am Schiller-Gymnasium");
        assertContains(text("A", person("A", "Eva", "1 EDUC Ausbildung zur Köchin")), "Ausbildung zur Köchin");
        assertEquals("", text("A", person("A", "Eva", "1 EDUC Studium", "1 EDUC Gymnasium", "1 EDUC Studium abgebrochen")));
    }

    @Test
    void onlyHappyFacts() throws Exception {
        String records = person("A", "Eva /Berg/", "1 BIRT", "2 DATE 1950", "1 DEAT", "2 DATE 2001", "2 PLAC Bonn",
                "1 OCCU Arbeitslos")
                + person("X", "Max /Ex/") + person("C", "Lea /Ex/")
                + family("F", "1 HUSB @X@", "1 WIFE @A@", "1 CHIL @C@", "1 MARR", "2 DATE 1970", "1 DIV Y");
        String text = text("A", records);
        assertContains(text, "1950", "ein Kind namens Lea.");
        for (String unhappy : List.of("2001", "Bonn", "Arbeitslos", "Max", "1970")) {
            assertFalse(text.contains(unhappy), text);
        }
        assertEquals("", text("A", person("A", "Eva /Berg/", "1 DEAT", "2 DATE 2001")));
    }

    @Test
    void partnersAndChildren() throws Exception {
        String persons = person("A", "Eva /Berg/") + person("B", "Tom /Neu/") + person("C", "Lea /Neu/")
                + person("D", "Ole /Neu/") + person("E", "Kai /Alt/");
        String unmarried = text("A", persons + family("F", "1 HUSB @B@", "1 WIFE @A@", "1 CHIL @C@", "1 CHIL @D@"));
        assertContains(unmarried, "mit Tom Neu", "zwei Kinder namens Lea und Ole.");
        String married = text("A", persons + family("F", "1 HUSB @B@", "1 WIFE @A@", "1 CHIL @C@", "1 MARR", "2 DATE JUL 1975"));
        assertContains(married, "im Sommer 1975", "Tom Neu", "ein Kind namens Lea.");
        assertEquals(1, married.split("Tom Neu", -1).length - 1, married);
        String twice = text("A", persons + family("F", "1 HUSB @B@", "1 WIFE @A@", "1 MARR", "2 DATE 1975")
                + family("G", "1 HUSB @E@", "1 WIFE @A@", "1 MARR"));
        assertEquals("Heiratete im Jahr 1975 Tom Neu und Kai Alt.", twice);
    }

    @Test
    void manyChildrenAreCounted() throws Exception {
        StringBuilder children = new StringBuilder();
        StringBuilder family = new StringBuilder("0 @F@ FAM\n1 WIFE @A@\n");
        for (int i = 0; i < 13; i++) {
            children.append(person("K" + i, "Kind" + i));
            family.append("1 CHIL @K").append(i).append("@\n");
        }
        assertContains(text("A", person("A", "Eva") + children + family), "13 Kinder.");
    }

    @Test
    void everyLanguageMakesCompleteSentencesAndKeepsThem() throws Exception {
        Texts.Language before = Texts.language();
        try {
            for (Texts.Language language : Texts.languages()) {
                if (language.isImported()) {
                    continue;
                }
                Texts.use(language.id());
                Set<String> texts = new HashSet<>();
                for (Person person : FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged")).getPersons()) {
                    String text = LifeText.of(person);
                    texts.add(text.substring(0, Math.min(8, text.length())));
                    assertEquals(text, LifeText.of(person));
                    assertTrue(text.endsWith("."), text);
                    assertFalse(text.matches(".*([{}\\[\\]|:]|  | [.,]|\\.\\.|story\\.).*"), text);
                    assertTrue(text.split("\\.( |$)").length <= LifeText.MAX_SENTENCES, text);
                }
                assertTrue(texts.size() > 1, "different wordings in " + language.id());
            }
        } finally {
            Texts.use(before.id());
        }
    }
}
