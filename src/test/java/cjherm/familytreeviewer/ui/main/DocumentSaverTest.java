package cjherm.familytreeviewer.ui.main;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DocumentSaverTest {

    @Test
    void importedFilesAreNeverOverwritten() {
        assertEquals(DocumentSaver.Step.SAVE_AS, DocumentSaver.firstStep(true, false));
        assertEquals(DocumentSaver.Step.SAVE_AS, DocumentSaver.firstStep(true, true));
    }

    @Test
    void onlyTheFirstSaveAsksAboutOverwriting() {
        assertEquals(DocumentSaver.Step.ASK_OVERWRITE, DocumentSaver.firstStep(false, false));
        assertEquals(DocumentSaver.Step.SAVE, DocumentSaver.firstStep(false, true));
    }

    @Test
    void suggestedNameStaysInTheSameFolder() {
        Path dir = Path.of("C:/family");
        assertEquals(dir.resolve("mueller.chronik"),
                DocumentSaver.suggestedNewFile(dir.resolve("mueller.ged"), true, "_edited"));
        assertEquals(dir.resolve("mueller_edited.chronik"),
                DocumentSaver.suggestedNewFile(dir.resolve("mueller.chronik"), false, "_edited"));
        assertEquals(dir.resolve("a.b_edited.chronik"),
                DocumentSaver.suggestedNewFile(dir.resolve("a.b.chronik"), false, "_edited"));
        assertEquals(dir.resolve(".hidden_edited.chronik"),
                DocumentSaver.suggestedNewFile(dir.resolve(".hidden"), false, "_edited"));
    }
}
