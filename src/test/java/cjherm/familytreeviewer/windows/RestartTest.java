package cjherm.familytreeviewer.windows;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RestartTest {

    @Test
    void commandStartsTheExeWithTheFileToReopen() {
        Path exe = Path.of("C:\\FTV\\FamilyTreeViewer.exe");
        assertEquals(List.of(exe.toString(), "C:\\Familie\\Müller.chronik"),
                Restart.command(exe, Path.of("C:\\Familie\\Müller.chronik")));
        assertEquals(List.of(exe.toString()), Restart.command(exe, null));
    }

    @Test
    void notAvailableOutsideTheBuiltExe() {
        // in tests (and when started from Gradle) jpackage.app-path is missing
        assertFalse(Restart.isAvailable());
    }
}
