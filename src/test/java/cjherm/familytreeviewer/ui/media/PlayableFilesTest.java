package cjherm.familytreeviewer.ui.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayableFilesTest {

    @TempDir
    Path dir;

    @Test
    void filmGetsAnMp4NameAndStaysUntouched() throws Exception {
        assertTrue(PlayableFiles.needsAlias("Feier.MOV"));
        assertFalse(PlayableFiles.needsAlias("Feier.mp4"));
        Path film = Files.write(dir.resolve("Feier.mov"), new byte[]{1, 2, 3});
        Path alias = PlayableFiles.alias(film, true).orElseThrow();
        assertTrue(alias.toString().endsWith(".mp4"));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(alias));
        assertEquals(alias, PlayableFiles.alias(film, true).orElseThrow(), "only made once");
        Files.delete(alias);
        assertTrue(Files.exists(film));
    }
}
