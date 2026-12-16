package cjherm.familytreeviewer.gedcom;

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GedcomParserTest {

    @Test
    void joinsContinuationLines() throws Exception {
        List<GedcomNode> records = new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NOTE Erste Zeile
                2 CONT Zweite
                2 CONC  Zeile
                0 TRLR
                """);
        assertEquals("Erste Zeile\nZweite Zeile", records.get(1).childValue("NOTE"));
    }

    @Test
    void rejectsFilesWithoutHeader() {
        assertThrows(GedcomParseException.class, () -> new GedcomParser().parse("Hallo Welt"));
    }

    @Test
    void decodesAnsiAsWindows1252() {
        byte[] bytes = "0 HEAD\n1 CHAR ANSI\n0 @I1@ INDI\n1 NAME Jörg /Müller/\n"
                .getBytes(Charset.forName("windows-1252"));
        assertEquals(true, GedcomParser.decode(bytes).contains("Jörg /Müller/"));
    }

    @Test
    void detectsUtf8WithoutCharDeclaration() {
        byte[] bytes = "0 HEAD\n0 @I1@ INDI\n1 NAME Jörg /Müller/\n".getBytes(StandardCharsets.UTF_8);
        assertEquals(true, GedcomParser.decode(bytes).contains("Jörg /Müller/"));
    }
}
