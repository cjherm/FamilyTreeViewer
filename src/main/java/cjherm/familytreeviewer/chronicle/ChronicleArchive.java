package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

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
 * Unpacks and packs a chronicle (ZIP archive).
 * <p>
 * Content: {@code chronik.xml} (family tree, media data, portraits). Up to format version 4 also {@code media/}
 * (images, audio, video; since version 5 they are in the media folder next to the file, see {@link MediaFiles}).
 * Chronicles up to version 3 also contain the family tree as {@code stammbaum.ged}.
 */
public final class ChronicleArchive {

    /** Family tree in chronicles up to format version 3 (only read any more). */
    public static final String GEDCOM_ENTRY = "stammbaum.ged";
    public static final String XML_ENTRY = "chronik.xml";
    /** Media inside chronicles up to format version 4 (only read any more). */
    public static final String MEDIA_DIR = "media";

    private ChronicleArchive() {
    }

    /** {@code true} if the file is a ZIP archive (that is, a chronicle, not a GEDCOM file). */
    public static boolean isArchive(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] magic = in.readNBytes(4);
            return magic.length == 4 && magic[0] == 'P' && magic[1] == 'K' && magic[2] == 3 && magic[3] == 4;
        }
    }

    /**
     * Unpacks the archive into {@code targetDir}. Entries that would end up outside the target
     * folder (e.g. {@code ../}) are rejected.
     */
    public static void extract(Path archive, Path targetDir) throws IOException {
        Path root = targetDir.toAbsolutePath().normalize();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Path target = root.resolve(entry.getName()).normalize();
                if (!target.startsWith(root) || target.equals(root)) {
                    throw new ProblemException(Problem.CHRONICLE_INVALID_ENTRY, entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(zip, target);
                }
            }
        }
    }

    /**
     * Packs the given files from {@code sourceDir} into a new archive.
     *
     * @param entries paths relative to {@code sourceDir} with "/" as separator; missing
     *                files are skipped
     */
    public static void create(Path sourceDir, List<String> entries, OutputStream out) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : entries) {
                Path file = sourceDir.resolve(name);
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                // Do not compress already compressed media (photos, audio, video) again:
                // it saves hardly any space and makes saving large videos slow.
                zip.setLevel(MediaType.COMPRESSED_EXTENSIONS.contains(MediaType.extension(name))
                        ? Deflater.NO_COMPRESSION : Deflater.DEFAULT_COMPRESSION);
                zip.putNextEntry(new ZipEntry(name));
                Files.copy(file, zip);
                zip.closeEntry();
            }
        }
    }
}
