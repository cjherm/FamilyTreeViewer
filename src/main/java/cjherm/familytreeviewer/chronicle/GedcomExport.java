package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomWriter;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.GedcomDate;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.windows.WindowsImaging;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Export of the family tree as GEDCOM 5.5.1, designed for the best possible compatibility with
 * other programs.
 * <ul>
 *   <li>Full header ({@code SOUR}, {@code DATE}, {@code SUBM}, {@code FILE},
 *       {@code GEDC VERS 5.5.1 / FORM LINEAGE-LINKED}, {@code CHAR UTF-8}); if there is no
 *       submitter ({@code SUBM}, required in 5.5.1), one is created.</li>
 *   <li>UTF-8, Windows line endings, lines of at most 255 characters ({@link GedcomWriter}).</li>
 *   <li>The program's own fields ({@link #APP_TAGS}) are left out; data of other programs
 *       is kept.</li>
 *   <li>Optionally, the media are copied into a folder next to the file and linked to the
 *       persons via {@code OBJE} (portrait image first, many programs take the first one as
 *       the main image), with title, date, place and description. GEDCOM has no tagged spots or portrait crops. Images many programs
 *       cannot open (WebP, AVIF, JPEG XL, camera RAW) are exported as JPG.</li>
 * </ul>
 */
public final class GedcomExport {

    /** The program's own fields, unknown to other programs. */
    static final Set<String> APP_TAGS = Set.of(Person.NAME_DAY_TAG, Person.NO_SIBLINGS_TAG,
            Person.LIFE_TEXT_TAG, FamilyTree.ID_TAG, FamilyTree.NAME_DAYS_TAG, FamilyTree.NAME_DAY_CALENDAR_TAG, FamilyTree.MEDIA_TAG);

    /** Header lines that are rewritten on export; all others stay. */
    private static final Set<String> REPLACED_HEAD_TAGS = Set.of("SOUR", "DATE", "SUBM", "FILE", "GEDC", "CHAR");

    /** Longest side of images converted to JPG; larger than most cameras deliver. */
    private static final int MAX_JPEG_SIDE = 8000;

    private static final String PROGRAM = "FamilyTreeViewer";

    /**
     * @param persons    number of exported persons
     * @param mediaFiles number of copied media files
     * @param mediaDir   folder with the media, or {@code null}
     */
    public record Result(int persons, int mediaFiles, Path mediaDir) {
    }

    /**
     * The words the export writes into files, in the user's language (the export itself has no texts).
     *
     * @param mediaFolder       name of the media folder for a GEDCOM file name without extension,
     *                          e.g. {@code familie} → {@code familie_Medien}
     * @param unknownSubmitter  name of the submitter record created when there is none
     * @param mediumName        file name for media without a usable title
     * @param mediaNote         date, place and description of a medium as one text, {@code null} without any
     */
    public record Words(UnaryOperator<String> mediaFolder, String unknownSubmitter, String mediumName,
                        Function<MediaItem, String> mediaNote) {
    }

    private GedcomExport() {
    }

    /** Folder for the media next to the GEDCOM file: {@code familie.ged} → {@code familie_Medien}. */
    static Path mediaDirFor(Path gedFile, Words words) {
        String name = gedFile.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return gedFile.resolveSibling(words.mediaFolder().apply(dot > 0 ? name.substring(0, dot) : name));
    }

    static Result export(List<GedcomNode> records, ChronicleData data, Function<MediaItem, Path> resolve,
                         Path target, boolean withMedia, Words words) throws IOException {
        Path absolute = target.toAbsolutePath().normalize();
        Map<String, String> mediaPaths = new LinkedHashMap<>();
        Path mediaDir = null;
        if (withMedia && !data.getMediaItems().isEmpty()) {
            mediaDir = mediaDirFor(absolute, words);
            mediaPaths = copyMedia(data, resolve, mediaDir, words.mediumName());
        }
        stopIfInterrupted();
        List<GedcomNode> prepared = prepare(records, absolute.getFileName().toString(), LocalDate.now(), words.unknownSubmitter());
        if (!mediaPaths.isEmpty()) {
            addMediaLinks(prepared, data, mediaPaths, words.mediaNote());
        }

        Path temp = absolute.resolveSibling(absolute.getFileName() + ".saving");
        try {
            new GedcomWriter().write(prepared, temp);
            Autosave.moveReplacing(temp, absolute);
        } finally {
            Files.deleteIfExists(temp);
        }
        int persons = (int) prepared.stream().filter(r -> r.getTag().equals("INDI")).count();
        return new Result(persons, mediaPaths.size(), mediaDir);
    }

    /** Copy of the records with a new header, without own fields, with {@code TRLR} at the end. */
    static List<GedcomNode> prepare(List<GedcomNode> records, String fileName, LocalDate today,
                                    String unknownSubmitter) {
        GedcomNode oldHead = null;
        List<GedcomNode> body = new ArrayList<>();
        for (GedcomNode record : records) {
            if (record.getTag().equals("HEAD")) {
                oldHead = oldHead == null ? record : oldHead;
            } else if (!record.getTag().equals("TRLR") && !APP_TAGS.contains(record.getTag())) {
                GedcomNode copy = record.deepCopy();
                removeAppTags(copy);
                body.add(copy);
            }
        }

        String submitter = submitter(oldHead, body);
        GedcomNode head = new GedcomNode(0, null, "HEAD", "");
        GedcomNode sour = head.addChild("SOUR", PROGRAM);
        sour.addChild("NAME", PROGRAM);
        head.addChild("DATE", GedcomDate.format(today));
        head.addChild("SUBM", submitter);
        head.addChild("FILE", fileName);
        GedcomNode gedc = head.addChild("GEDC", "");
        gedc.addChild("VERS", "5.5.1");
        gedc.addChild("FORM", "LINEAGE-LINKED");
        head.addChild("CHAR", "UTF-8");
        if (oldHead != null) {
            for (GedcomNode child : oldHead.getChildren()) {
                if (!REPLACED_HEAD_TAGS.contains(child.getTag()) && !APP_TAGS.contains(child.getTag())) {
                    head.addChild(child.deepCopy());
                }
            }
        }

        List<GedcomNode> result = new ArrayList<>();
        result.add(head);
        if (body.stream().noneMatch(r -> submitter.equals(r.getXref()))) {
            GedcomNode subm = new GedcomNode(0, submitter, "SUBM", "");
            subm.addChild("NAME", unknownSubmitter);
            result.add(subm);
        }
        result.addAll(body);
        result.add(new GedcomNode(0, null, "TRLR", ""));
        return result;
    }

    /** Existing submitter (from the header or the first SUBM record), otherwise a free identifier. */
    private static String submitter(GedcomNode oldHead, List<GedcomNode> body) {
        Set<String> xrefs = new HashSet<>();
        String firstSubmitter = null;
        for (GedcomNode record : body) {
            if (record.getXref() != null) {
                xrefs.add(record.getXref());
                if (firstSubmitter == null && record.getTag().equals("SUBM")) {
                    firstSubmitter = record.getXref();
                }
            }
        }
        String referenced = oldHead == null ? "" : oldHead.childValue("SUBM");
        if (referenced != null && xrefs.contains(referenced)) {
            return referenced;
        }
        if (firstSubmitter != null) {
            return firstSubmitter;
        }
        String xref = "@SUBM@";
        for (int i = 1; xrefs.contains(xref); i++) {
            xref = "@SUBM" + i + "@";
        }
        return xref;
    }

    private static void removeAppTags(GedcomNode node) {
        for (GedcomNode child : List.copyOf(node.getChildren())) {
            if (APP_TAGS.contains(child.getTag())) {
                node.removeChild(child);
            } else {
                removeAppTags(child);
            }
        }
    }

    /**
     * Copies all media with readable names (titles) into {@code dir}.
     *
     * @return file in the chronicle → path relative to the GEDCOM file (with "/")
     */
    private static Map<String, String> copyMedia(ChronicleData data, Function<MediaItem, Path> resolve, Path dir,
                                                 String mediumName)
            throws IOException {
        Files.createDirectories(dir);
        Map<String, String> paths = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        for (MediaItem image : data.getMediaItems()) {
            stopIfInterrupted();
            Path source = resolve.apply(image);
            if (!Files.isRegularFile(source)) {
                continue;
            }
            String extension = MediaType.extension(image.file());
            String base = safeFileName(image.title() != null ? image.title() : mediumName, mediumName);
            String name = null;
            if (MediaType.isSpecialImage(image.file())) {
                name = freeName(base, ".jpg", used);
                try {
                    WindowsImaging.convertToJpeg(source, dir.resolve(name), MAX_JPEG_SIDE);
                } catch (IOException e) {
                    Log.warn("file", "Exported a " + extension + " image without converting it", e);
                    Files.deleteIfExists(dir.resolve(name));
                    used.remove(name.toLowerCase(Locale.ROOT));
                    name = null;
                }
            }
            if (name == null) {
                name = freeName(base, extension, used);
                Files.copy(source, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            paths.put(image.file(), dir.getFileName() + "/" + name);
        }
        return paths;
    }

    /** A file name not used yet; it is added to {@code used}. */
    private static String freeName(String base, String extension, Set<String> used) {
        String name = base + extension;
        for (int i = 2; !used.add(name.toLowerCase(Locale.ROOT)); i++) {
            name = base + " (" + i + ")" + extension;
        }
        return name;
    }

    /** The export runs in the background; cancelling it interrupts the thread. */
    private static void stopIfInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Export cancelled");
        }
    }

    /** Without characters Windows does not allow in file names; at most 80 characters. */
    static String safeFileName(String title, String fallback) {
        String name = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        name = name.replaceAll("[. ]+$", "");
        if (name.length() > 80) {
            name = name.substring(0, 80).strip();
        }
        return name.isEmpty() ? fallback : name;
    }

    /** Appends one {@code OBJE} per linked medium to every person (portrait image first). */
    private static void addMediaLinks(List<GedcomNode> records, ChronicleData data, Map<String, String> paths,
                                      Function<MediaItem, String> mediaNote) {
        for (GedcomNode record : records) {
            if (!record.getTag().equals("INDI") || record.getXref() == null) {
                continue;
            }
            String id = record.getXref();
            List<MediaItem> media = new ArrayList<>(data.getMediaItems().stream().filter(i -> i.shows(id)).toList());
            Portrait portrait = data.getPortrait(id);
            if (portrait != null) {
                MediaItem source = data.getMediaItem(portrait.file());
                if (source != null) {
                    media.remove(source);
                    media.add(0, source);
                }
            }
            for (MediaItem image : media) {
                String path = paths.get(image.file());
                if (path == null) {
                    continue;
                }
                GedcomNode obje = record.addChild("OBJE", "");
                GedcomNode file = obje.addChild("FILE", path);
                file.addChild("FORM", form(path));
                if (image.title() != null && !image.title().isBlank()) {
                    obje.addChild("TITL", image.title());
                }
                String note = mediaNote.apply(image);
                if (note != null) {
                    obje.addChild("NOTE", note);
                }
            }
        }
    }

    /** File format for {@code FORM}: extension without dot, with the short forms common in GEDCOM. */
    static String form(String file) {
        String extension = MediaType.extension(file).toLowerCase(Locale.ROOT);
        String form = extension.startsWith(".") ? extension.substring(1) : extension;
        Map<String, String> aliases = new HashMap<>(Map.of("jpeg", "jpg", "tiff", "tif"));
        return aliases.getOrDefault(form, form);
    }
}
