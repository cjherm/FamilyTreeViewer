package cjherm.familytreeviewer.ui.main;

import org.junit.jupiter.api.Test;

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
}
