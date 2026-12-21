package cjherm.familytreeviewer.chronicle;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChronicleNameTest {

    @TempDir
    Path base;

    @ParameterizedTest
    @ValueSource(strings = {"MeineChronik1", "Familie_Müller", "Stammbaum-2026", "Ahnen.Polen", "Zoë", "a"})
    void usableNames(String name) {
        assertEquals(Optional.empty(), ChronicleName.check(name, base));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Meine Chronik", "a\\b", "a/b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b", "a\tb"})
    void spacesAndCharactersWindowsDoesNotAllow(String name) {
        assertEquals(Optional.of(ChronicleName.Problem.INVALID_CHARACTERS), ChronicleName.check(name, base));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CON", "con", "Nul", "COM1", "lpt9", "aux.familie"})
    void namesWindowsReserves(String name) {
        assertEquals(Optional.of(ChronicleName.Problem.RESERVED), ChronicleName.check(name, base));
    }

    @Test
    void otherProblems() {
        assertEquals(Optional.of(ChronicleName.Problem.EMPTY), ChronicleName.check("", base));
        assertEquals(Optional.of(ChronicleName.Problem.TRAILING_DOT), ChronicleName.check("Familie.", base));
        assertEquals(Optional.of(ChronicleName.Problem.TOO_LONG), ChronicleName.check("x".repeat(61), base));
        assertEquals(Optional.empty(), ChronicleName.check("x".repeat(60), base));
        assertEquals(Optional.empty(), ChronicleName.check("CONTRA", base), "only the exact device names");
    }

    @Test
    void anExistingFolderIsTakenAlsoInOtherCase() throws IOException {
        Files.createDirectory(base.resolve("Familie"));
        assertEquals(Optional.of(ChronicleName.Problem.EXISTS), ChronicleName.check("Familie", base));
        assertEquals(Optional.of(ChronicleName.Problem.EXISTS), ChronicleName.check("FAMILIE", base));
    }

    @Test
    void fileLiesInItsOwnFolder() {
        assertEquals(base.resolve("MeineChronik1").resolve("MeineChronik1.chronik"),
                ChronicleName.file(base, "MeineChronik1"));
        assertEquals(Path.of("C:\\Users\\x\\Documents", "FamilyTreeViewer"),
                ChronicleName.baseFolder(Path.of("C:\\Users\\x\\Documents")));
    }

    @Test
    void suggestionFromAFileName() {
        assertEquals("familie_mueller", ChronicleName.suggest("familie mueller.ged"));
        assertEquals("Ahnen", ChronicleName.suggest("  Ahnen?.GED"));
        assertEquals("a.b", ChronicleName.suggest("a.b..ged"));
        assertEquals("", ChronicleName.suggest("<>.ged"));
    }
}
