package cjherm.familytreeviewer.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cjherm.familytreeviewer.gedcom.GedcomWriter;
import cjherm.familytreeviewer.ui.format.LifeText;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The user's own text about a life, stored instead of the one made from the data. */
class OwnLifeTextTest {

    private static final String OWN = "Eva liebte das Meer.\n\nSie malte – " + "sehr gern und viel, ".repeat(20) + "jeden Tag.";

    @TempDir
    Path dir;
    private FamilyTree tree;
    private Person eva;

    @BeforeEach
    void load() throws Exception {
        Path file = dir.resolve("a.ged");
        Files.writeString(file, "0 HEAD\n0 @A@ INDI\n1 NAME Eva /Berg/\n1 BIRT\n2 DATE 1950\n0 TRLR\n");
        tree = FamilyTree.load(file);
        eva = tree.getPerson("@A@");
    }

    @Test
    void replacesTheAutomaticTextUntilItIsRemoved() {
        String automatic = LifeText.of(eva);
        assertFalse(automatic.isEmpty());
        assertEquals(automatic, LifeText.shown(eva));

        assertTrue(tree.updatePerson(eva, PersonData.of(eva).withLifeText(OWN)));
        assertEquals(OWN, LifeText.shown(eva));
        assertEquals(automatic, LifeText.of(eva));
        assertFalse(tree.updatePerson(eva, PersonData.of(eva)));

        tree.updatePerson(eva, PersonData.of(eva).withLifeText(null).withNoChildren(true));
        assertEquals(OWN, eva.getLifeText(), "null leaves it unchanged");

        tree.updatePerson(eva, PersonData.of(eva).withLifeText(""));
        assertNull(eva.getLifeText());
        assertEquals(automatic, LifeText.shown(eva));
        tree.undo();
        assertEquals(OWN, eva.getLifeText());
    }

    @Test
    void survivesSaving() throws Exception {
        tree.updatePerson(eva, PersonData.of(eva).withLifeText(OWN));
        Path saved = dir.resolve("b.ged");
        new GedcomWriter().write(tree.getRecords(), saved);
        assertEquals(OWN, FamilyTree.load(saved).getPerson("@A@").getLifeText());
    }
}
