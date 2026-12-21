package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Backups of a chronicle file in the folder {@code Backups} next to it. */
class BackupsTest {

    @TempDir
    Path dir;

    private Path chronicle() {
        return dir.resolve("Familie").resolve("Familie.chronik");
    }

    private static Clock at(int day, int hour) {
        return Clock.fixed(LocalDateTime.of(2026, 12, day, hour, 30, 5).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    /** A saved chronicle in its own folder, closed again. */
    private void saveChronicle() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        try (ChronicleDocument doc = ChronicleDocument.open(ged)) {
            doc.saveAs(chronicle());
            doc.save(); // the document created the file: no backup
        }
    }

    @Test
    void onlyTheFirstSaveAfterOpeningMakesABackup() throws Exception {
        saveChronicle();
        assertFalse(Backups.exist(chronicle()), "a file created in this session has nothing to back up");
        byte[] before = Files.readAllBytes(chronicle());

        try (ChronicleDocument doc = ChronicleDocument.open(chronicle())) {
            doc.save();
            doc.save();
        }
        List<Backups.Backup> backups = Backups.list(chronicle());
        assertEquals(1, backups.size());
        assertEquals(chronicle().resolveSibling("Backups"), backups.get(0).file().getParent());
        assertTrue(backups.get(0).file().getFileName().toString()
                .matches("Familie_\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}\\.chronik\\.bak"));
        assertArrayEquals(before, Files.readAllBytes(backups.get(0).file()));
    }

    @Test
    void keepsTheNewestThree() throws Exception {
        saveChronicle();
        for (int day = 1; day <= 5; day++) {
            Backups.create(chronicle(), at(day, 10));
        }
        List<Backups.Backup> backups = Backups.list(chronicle());
        assertEquals(3, backups.size());
        assertEquals(List.of(5, 4, 3), backups.stream().map(b -> b.time().getDayOfMonth()).toList());
        assertTrue(Files.exists(chronicle().resolveSibling("Backups/Familie_2026-12-05_10-30-05.chronik.bak")));
    }

    @Test
    void twoBackupsInTheSameSecondBothStay() throws Exception {
        saveChronicle();
        Path first = Backups.create(chronicle(), at(1, 10));
        Path second = Backups.create(chronicle(), at(1, 10));
        assertEquals("Familie_2026-12-01_10-30-05_2.chronik.bak", second.getFileName().toString());
        assertEquals(second, Backups.list(chronicle()).get(0).file(), "the later one counts as newer");
        assertTrue(Files.exists(first));
    }

    @Test
    void backupsOfAnotherChronicleInTheSameFolderAreNotCounted() throws Exception {
        saveChronicle();
        Path other = chronicle().resolveSibling("Familie_2.chronik");
        Files.copy(chronicle(), other);
        Backups.create(other, at(1, 10));
        Backups.create(chronicle(), at(2, 10));
        assertEquals(1, Backups.list(chronicle()).size());
        assertEquals(1, Backups.list(other).size());
    }

    @Test
    void restoringKeepsTheCurrentFileAsABackup() throws Exception {
        saveChronicle();
        byte[] old = Files.readAllBytes(chronicle());
        Backups.create(chronicle(), at(1, 10));
        byte[] current = otherChronicle();
        Files.write(chronicle(), current);

        Backups.restore(Backups.list(chronicle()).get(0), chronicle(), true, at(20, 12));
        assertArrayEquals(old, Files.readAllBytes(chronicle()));
        Backups.Backup newest = Backups.list(chronicle()).get(0);
        assertArrayEquals(current, Files.readAllBytes(newest.file()), "the replaced state is the newest backup");
    }

    @Test
    void restoringTheOldestOfThreeStillWorks() throws Exception {
        saveChronicle();
        byte[] oldest = Files.readAllBytes(chronicle());
        Backups.create(chronicle(), at(1, 10));
        Files.write(chronicle(), new byte[] {1});
        Backups.create(chronicle(), at(2, 10));
        Backups.create(chronicle(), at(3, 10));
        Files.write(chronicle(), new byte[] {2});
        Backups.Backup first = Backups.list(chronicle()).get(2);

        // keeping the current file would push the chosen backup out of the three
        Backups.restore(first, chronicle(), true, at(4, 10));
        assertArrayEquals(oldest, Files.readAllBytes(chronicle()));
    }

    @Test
    void aFileThatCouldNotBeOpenedIsPutAsideAndNeverPushesABackupOut() throws Exception {
        saveChronicle();
        byte[] good = Files.readAllBytes(chronicle());
        for (int day = 1; day <= 3; day++) {
            Backups.create(chronicle(), at(day, 10));
        }
        Files.write(chronicle(), new byte[] {'P', 'K', 3, 4, 0}); // cut off
        assertFalse(Backups.isReadable(chronicle()));

        Backups.restore(Backups.list(chronicle()).get(0), chronicle(), false, at(9, 8));
        assertArrayEquals(good, Files.readAllBytes(chronicle()));
        assertEquals(3, Backups.list(chronicle()).size());
        Path damaged = chronicle().resolveSibling("Backups/Familie_2026-12-09_08-30-05.chronik.damaged");
        assertArrayEquals(new byte[] {'P', 'K', 3, 4, 0}, Files.readAllBytes(damaged));
    }

    @Test
    void movingAChronicleTakesItsBackupsAlong() throws Exception {
        saveChronicle();
        try (ChronicleDocument doc = ChronicleDocument.open(chronicle())) {
            doc.save();
            Path target = dir.resolve("Neu").resolve("Neu.chronik");
            assertTrue(doc.moveTo(target));
            assertEquals(1, Backups.list(target).size());
            assertTrue(Backups.list(target).get(0).file().getFileName().toString().startsWith("Neu_"));
        }
        assertFalse(Files.exists(chronicle().getParent()), "the old folder is gone, backups included");
    }

    /** A small archive that can be read as a chronicle (ZIP with {@code chronik.xml}). */
    private static byte[] otherChronicle() throws Exception {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
            zip.putNextEntry(new java.util.zip.ZipEntry("chronik.xml"));
            zip.write("<chronik/>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    @Test
    void noBackupsWithoutAFolder() throws Exception {
        assertEquals(List.of(), Backups.list(chronicle()));
        assertFalse(Backups.exist(chronicle()));
        assertTrue(Backups.newest(chronicle()).isEmpty());
    }
}
