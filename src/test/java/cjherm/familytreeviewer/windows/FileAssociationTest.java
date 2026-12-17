package cjherm.familytreeviewer.windows;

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
        // in tests (and when started from Gradle) jpackage.app-path is missing
        assertFalse(FileAssociation.isAvailable());
    }
}
