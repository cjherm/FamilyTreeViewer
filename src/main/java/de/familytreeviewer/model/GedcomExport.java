package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;
import de.familytreeviewer.gedcom.GedcomWriter;

import java.io.IOException;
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

/**
 * Export des Stammbaums als GEDCOM 5.5.1 – auf größtmögliche Verträglichkeit mit anderen
 * Programmen ausgelegt.
 * <ul>
 *   <li>Vollständiger Kopf ({@code SOUR}, {@code DATE}, {@code SUBM}, {@code FILE},
 *       {@code GEDC VERS 5.5.1 / FORM LINEAGE-LINKED}, {@code CHAR UTF-8}); fehlt ein Einsender
 *       ({@code SUBM}, Pflicht in 5.5.1), wird einer angelegt.</li>
 *   <li>UTF-8, Windows-Zeilenenden, Zeilen höchstens 255 Zeichen ({@link GedcomWriter}).</li>
 *   <li>Eigene Felder des Programms ({@link #APP_TAGS}) entfallen; Angaben anderer Programme
 *       bleiben erhalten.</li>
 *   <li>Optional werden die Medien in einen Ordner neben der Datei kopiert und per {@code OBJE}
 *       mit den Personen verknüpft (das Porträt-Bild zuerst, viele Programme nehmen das erste
 *       als Hauptbild). Markierte Stellen und Porträt-Ausschnitte kennt GEDCOM nicht.</li>
 * </ul>
 */
public final class GedcomExport {

    /** Eigene Felder des Programms, die andere Programme nicht kennen. */
    static final Set<String> APP_TAGS = Set.of(Person.NAME_DAY_TAG, Person.NO_SIBLINGS_TAG);

    /** Kopfzeilen, die beim Export neu geschrieben werden; alle übrigen bleiben. */
    private static final Set<String> REPLACED_HEAD_TAGS = Set.of("SOUR", "DATE", "SUBM", "FILE", "GEDC", "CHAR");

    private static final String PROGRAM = "FamilyTreeViewer";

    /**
     * @param persons    Anzahl der exportierten Personen
     * @param mediaFiles Anzahl der kopierten Mediendateien
     * @param mediaDir   Ordner mit den Medien, oder {@code null}
     */
    public record Result(int persons, int mediaFiles, Path mediaDir) {
    }

    private GedcomExport() {
    }

    /** Ordner für die Medien neben der GEDCOM-Datei: {@code familie.ged} → {@code familie_Medien}. */
    public static Path mediaDirFor(Path gedFile) {
        String name = gedFile.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return gedFile.resolveSibling((dot > 0 ? name.substring(0, dot) : name) + "_Medien");
    }

    static Result export(List<GedcomNode> records, ChronikData data, Function<ChronikImage, Path> resolve,
                         Path target, boolean withMedia) throws IOException {
        Path absolute = target.toAbsolutePath().normalize();
        Map<String, String> mediaPaths = new LinkedHashMap<>();
        Path mediaDir = null;
        if (withMedia && !data.getImages().isEmpty()) {
            mediaDir = mediaDirFor(absolute);
            mediaPaths = copyMedia(data, resolve, mediaDir);
        }
        List<GedcomNode> prepared = prepare(records, absolute.getFileName().toString(), LocalDate.now());
        if (!mediaPaths.isEmpty()) {
            addMediaLinks(prepared, data, mediaPaths);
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

    /** Kopie der Datensätze mit neuem Kopf, ohne eigene Felder, mit {@code TRLR} am Ende. */
    static List<GedcomNode> prepare(List<GedcomNode> records, String fileName, LocalDate today) {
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
            subm.addChild("NAME", "Unbekannt");
            result.add(subm);
        }
        result.addAll(body);
        result.add(new GedcomNode(0, null, "TRLR", ""));
        return result;
    }

    /** Vorhandener Einsender (aus dem Kopf oder der erste SUBM-Datensatz), sonst eine freie Kennung. */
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
     * Kopiert alle Medien mit lesbaren Namen (Titel) in {@code dir}.
     *
     * @return Datei in der Chronik → Pfad relativ zur GEDCOM-Datei (mit „/“)
     */
    private static Map<String, String> copyMedia(ChronikData data, Function<ChronikImage, Path> resolve, Path dir)
            throws IOException {
        Files.createDirectories(dir);
        Map<String, String> paths = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        for (ChronikImage image : data.getImages()) {
            Path source = resolve.apply(image);
            if (!Files.isRegularFile(source)) {
                continue;
            }
            String extension = MediaType.extension(image.file());
            String base = safeFileName(image.title() != null ? image.title() : "Medium");
            String name = base + extension;
            for (int i = 2; !used.add(name.toLowerCase(Locale.ROOT)); i++) {
                name = base + " (" + i + ")" + extension;
            }
            Files.copy(source, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            paths.put(image.file(), dir.getFileName() + "/" + name);
        }
        return paths;
    }

    /** Ohne Zeichen, die Windows in Dateinamen nicht erlaubt; höchstens 80 Zeichen. */
    static String safeFileName(String title) {
        String name = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        name = name.replaceAll("[. ]+$", "");
        if (name.length() > 80) {
            name = name.substring(0, 80).strip();
        }
        return name.isEmpty() ? "Medium" : name;
    }

    /** Hängt an jede Person ein {@code OBJE} je verknüpftem Medium an (Porträt-Bild zuerst). */
    private static void addMediaLinks(List<GedcomNode> records, ChronikData data, Map<String, String> paths) {
        for (GedcomNode record : records) {
            if (!record.getTag().equals("INDI") || record.getXref() == null) {
                continue;
            }
            String id = record.getXref();
            List<ChronikImage> media = new ArrayList<>(data.getImages().stream().filter(i -> i.shows(id)).toList());
            Portrait portrait = data.getPortrait(id);
            if (portrait != null) {
                ChronikImage source = data.getImage(portrait.file());
                if (source != null) {
                    media.remove(source);
                    media.add(0, source);
                }
            }
            for (ChronikImage image : media) {
                String path = paths.get(image.file());
                if (path == null) {
                    continue;
                }
                GedcomNode obje = record.addChild("OBJE", "");
                GedcomNode file = obje.addChild("FILE", path);
                file.addChild("FORM", form(image.file()));
                if (image.title() != null && !image.title().isBlank()) {
                    obje.addChild("TITL", image.title());
                }
            }
        }
    }

    /** Dateiformat für {@code FORM}: Endung ohne Punkt, mit den in GEDCOM üblichen Kurzformen. */
    static String form(String file) {
        String extension = MediaType.extension(file).toLowerCase(Locale.ROOT);
        String form = extension.startsWith(".") ? extension.substring(1) : extension;
        Map<String, String> aliases = new HashMap<>(Map.of("jpeg", "jpg", "tiff", "tif"));
        return aliases.getOrDefault(form, form);
    }
}
