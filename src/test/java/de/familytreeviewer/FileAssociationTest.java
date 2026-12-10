package de.familytreeviewer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FileAssociationTest {

    @Test
    void regValuesEscapeBackslashesAndQuotes() {
        assertEquals("\"C:\\\\Programme\\\\FTV\\\\app\\\\chronik.ico\"",
                FileAssociation.quote("C:\\Programme\\FTV\\app\\chronik.ico"));
        assertEquals("\"\\\"C:\\\\a b\\\\FTV.exe\\\" \\\"%1\\\"\"",
                FileAssociation.quote("\"C:\\a b\\FTV.exe\" \"%1\""));
    }

    @Test
    void notAvailableOutsideTheBuiltExe() {
        // In Tests (und beim Start aus Gradle) fehlt jpackage.app-path
        assertFalse(FileAssociation.isAvailable());
    }
}
