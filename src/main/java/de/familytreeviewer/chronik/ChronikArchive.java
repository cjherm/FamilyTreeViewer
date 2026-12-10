package de.familytreeviewer.chronik;

import de.familytreeviewer.model.MediaType;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Packt eine Chronik (ZIP-Archiv) aus bzw. ein.
 * <p>
 * Inhalt: {@code stammbaum.ged} (GEDCOM), {@code chronik.xml} (Zusatzangaben) und
 * {@code media/} (Bilder usw.).
 */
public final class ChronikArchive {

    public static final String GEDCOM_ENTRY = "stammbaum.ged";
    public static final String XML_ENTRY = "chronik.xml";
    public static final String MEDIA_DIR = "media";

    private ChronikArchive() {
    }

    /** {@code true}, wenn die Datei ein ZIP-Archiv ist (also eine Chronik, keine GEDCOM-Datei). */
    public static boolean isArchive(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] magic = in.readNBytes(4);
            return magic.length == 4 && magic[0] == 'P' && magic[1] == 'K' && magic[2] == 3 && magic[3] == 4;
        }
    }

    /**
     * Entpackt das Archiv nach {@code targetDir}. Einträge, die außerhalb des Zielordners
     * landen würden (z. B. {@code ../}), werden abgelehnt.
     */
    public static void extract(Path archive, Path targetDir) throws IOException {
        Path root = targetDir.toAbsolutePath().normalize();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Path target = root.resolve(entry.getName()).normalize();
                if (!target.startsWith(root) || target.equals(root)) {
                    throw new IOException("Ungültiger Eintrag in der Chronik: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(zip, target);
                }
            }
        }
        if (!Files.isRegularFile(root.resolve(GEDCOM_ENTRY))) {
            throw new IOException("Keine gültige Chronik: " + GEDCOM_ENTRY + " fehlt.");
        }
    }

    /**
     * Packt die angegebenen Dateien aus {@code sourceDir} in ein neues Archiv.
     *
     * @param entries Pfade relativ zu {@code sourceDir} mit „/“ als Trenner; fehlende
     *                Dateien werden übersprungen
     */
    public static void create(Path sourceDir, List<String> entries, OutputStream out) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : entries) {
                Path file = sourceDir.resolve(name);
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                // Bereits komprimierte Medien (Fotos, Audio, Video) nicht erneut komprimieren:
                // spart kaum Platz und macht das Speichern großer Videos langsam.
                zip.setLevel(MediaType.COMPRESSED_EXTENSIONS.contains(MediaType.extension(name))
                        ? Deflater.NO_COMPRESSION : Deflater.DEFAULT_COMPRESSION);
                zip.putNextEntry(new ZipEntry(name));
                Files.copy(file, zip);
                zip.closeEntry();
            }
        }
    }
}
