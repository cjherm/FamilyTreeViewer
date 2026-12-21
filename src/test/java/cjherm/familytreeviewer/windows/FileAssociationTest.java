package cjherm.familytreeviewer.windows;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileAssociationTest {

    private static final Path EXE = Path.of("C:\\FTV\\FamilyTreeViewer.exe");
    private static final Path ICON = Path.of("C:\\FTV\\app\\chronik.ico");
    private static final String GED_ICON = "C:\\FTV\\app\\ged.ico";
    private static final String GED_KEY = "[HKEY_CURRENT_USER\\Software\\Classes\\.ged]";

    @Test
    void gedcomIsAlwaysOfferedUnderOpenWith() {
        String reg = FileAssociation.registration(EXE, ICON, GED_ICON, "Chronik", "GEDCOM", false);
        assertTrue(reg.contains("[HKEY_CURRENT_USER\\Software\\Classes\\FamilyTreeViewer.Gedcom\\shell\\open\\command]"));
        assertTrue(reg.contains("[HKEY_CURRENT_USER\\Software\\Classes\\.ged\\OpenWithProgids]\r\n"
                + "\"FamilyTreeViewer.Gedcom\"=\"\""));
        assertTrue(reg.contains("[HKEY_CURRENT_USER\\Software\\Classes\\FamilyTreeViewer.Gedcom\\DefaultIcon]\r\n"
                + "@=\"C:\\\\FTV\\\\app\\\\ged.ico\""), "own icon for .ged files");
        // another program opens .ged: its setting stays
        assertFalse(reg.contains(GED_KEY));
    }

    @Test
    void gedcomOpensWithTheProgramIfNoOtherIsSet() {
        String reg = FileAssociation.registration(EXE, ICON, GED_ICON, "Chronik", "GEDCOM", true);
        assertTrue(reg.contains(GED_KEY + "\r\n@=\"FamilyTreeViewer.Gedcom\""));
        assertTrue(reg.contains("[HKEY_CURRENT_USER\\Software\\Classes\\.chronik]\r\n@=\"FamilyTreeViewer.Chronik\""));
    }

    @Test
    void removalKeepsOtherProgramsGedcomEntries() {
        String reg = FileAssociation.removal(true, false);
        assertTrue(reg.contains("[-HKEY_CURRENT_USER\\Software\\Classes\\FamilyTreeViewer.Gedcom]"));
        assertTrue(reg.contains("\"FamilyTreeViewer.Gedcom\"=-"));
        assertFalse(reg.contains("[-HKEY_CURRENT_USER\\Software\\Classes\\.ged]"), "the .ged key itself is never deleted");
        assertFalse(reg.contains("@=-"), "another program's default stays");
        assertTrue(FileAssociation.removal(true, true).contains(GED_KEY + "\r\n@=-"));
    }

    @Test
    void readsTheDefaultValueOfARegQuery() {
        assertEquals("Ahnenblatt.Gedcom", FileAssociation.registryText(
                "\r\nHKEY_CURRENT_USER\\Software\\Classes\\.ged\r\n    (Standard)    REG_SZ    Ahnenblatt.Gedcom\r\n"));
        assertEquals("", FileAssociation.registryText("    (Standard)    REG_SZ    (Wert nicht festgelegt)\r\n"));
        assertEquals("", FileAssociation.registryText(""));
    }

    @Test
    void regValuesEscapeBackslashesAndQuotes() {
        assertEquals("\"C:\\\\Programme\\\\FTV\\\\app\\\\chronik.ico\"",
                FileAssociation.quote("C:\\Programme\\FTV\\app\\chronik.ico"));
        assertEquals("\"\\\"C:\\\\a b\\\\FTV.exe\\\" \\\"%1\\\"\"",
                FileAssociation.quote("\"C:\\a b\\FTV.exe\" \"%1\""));
    }

    @Test
    void notAvailableOutsideTheBuiltExe() {
        // in tests (and when started from Gradle) jpackage.app-path is missing
        assertFalse(FileAssociation.isAvailable());
    }
}
