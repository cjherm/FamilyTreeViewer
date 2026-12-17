package cjherm.familytreeviewer.gedcom;

import cjherm.familytreeviewer.TestData;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GedcomWriterTest {

    @Test
    void writesSampleFileUnchanged() throws Exception {
        Path sample = TestData.SAMPLE;
        List<GedcomNode> records = new GedcomParser().parse(sample);

        String written = new GedcomWriter().format(records);

        List<String> expected = Files.readString(sample, StandardCharsets.UTF_8).lines().toList();
        assertEquals(expected, written.lines().toList());
        assertTrue(written.contains("\r\n"));
    }

    @Test
    void writesMultilineValuesAsCont() throws Exception {
        List<GedcomNode> records = new GedcomParser().parse("""
                0 HEAD
                1 CHAR ANSI
                0 @I1@ INDI
                1 NOTE Erste Zeile
                2 CONT
                2 CONT Dritte Zeile
                1 SEX M
                0 TRLR
                """);
        String written = new GedcomWriter().format(records);
        assertEquals(List.of(
                "0 HEAD",
                "1 CHAR UTF-8",
                "0 @I1@ INDI",
                "1 NOTE Erste Zeile",
                "2 CONT",
                "2 CONT Dritte Zeile",
                "1 SEX M",
                "0 TRLR"), written.lines().toList());
    }

    @Test
    void splitsLongValuesWithConcAndReadsThemBack() throws Exception {
        String longText = "Wort ".repeat(120).trim();
        List<GedcomNode> records = new GedcomParser().parse("0 HEAD\n0 @I1@ INDI\n1 NOTE " + longText + "\n0 TRLR\n");

        String written = new GedcomWriter().format(records);

        assertTrue(written.lines().anyMatch(l -> l.startsWith("2 CONC ")));
        assertTrue(written.lines().allMatch(l -> l.length() <= 255));
        assertTrue(written.lines().noneMatch(l -> l.endsWith(" ")));
        List<GedcomNode> reread = new GedcomParser().parse(written);
        assertEquals(longText, reread.get(1).childValue("NOTE"));
    }
}
