package cjherm.familytreeviewer.ui.help;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The text of the user manual, one file per part ({@code manual/default/reference.md} …) in a small subset of
 * Markdown:
 * <pre>{@code
 * # Person page {#person-page}        chapter
 * ## Portrait {#person-portrait}      section; its ID is what the question mark pointer opens
 * A paragraph with **bold**, [a link](#person-page) and {menu.open}.
 * 1. a numbered step
 * - a list item
 * > a tip
 * }</pre>
 * {@code {menu.open}} is replaced by the text with that key, so the manual names every button exactly as it is on the
 * screen, in every language of the program.
 * <p>
 * Another language is a folder named like its language file (e.g. {@code manual/german}); parts missing there are
 * shown in English.
 */
final class Manual {

    enum SpanType { PLAIN, BOLD, LABEL, LINK }

    /** @param target ID a link leads to, otherwise {@code null} */
    record Span(SpanType type, String text, String target) {
    }

    enum BlockType { TEXT, STEP, BULLET, TIP }

    record Block(BlockType type, List<Span> spans) {
        String text() {
            StringBuilder text = new StringBuilder();
            spans.forEach(span -> text.append(span.text()));
            return text.toString();
        }
    }

    record Section(String id, String title, List<Block> blocks) {
    }

    /** @param sections the first one is the introduction, with the ID and title of the chapter */
    record Chapter(String id, String title, List<Section> sections) {
    }

    /** @param name file name without extension, also the end of its text key {@code manual.part.…} */
    record Part(String name, List<Chapter> chapters) {
    }

    /** Where an entry is. */
    record Place(Part part, Chapter chapter, Section section) {
    }

    /** The parts in reading order; one without a file is left out. */
    private static final List<String> PARTS = List.of("quickStart", "guide", "reference");
    private static final String FOLDER = "/cjherm/familytreeviewer/manual/";
    private static final String DEFAULT_LANGUAGE = "default";

    private static final Pattern HEADING = Pattern.compile("(##?) (.+?) \\{#([a-z0-9-]+)}");
    private static final Pattern STEP = Pattern.compile("\\d+\\. (.+)");
    static final Pattern LABEL = Pattern.compile("\\{([a-zA-Z]+(?:\\.[a-zA-Z0-9]+)+)}");
    private static final Pattern SPAN = Pattern.compile(
            "\\*\\*(.+?)\\*\\*|\\[(.+?)]\\(#([a-z0-9-]+)\\)|" + LABEL.pattern());

    private final List<Part> parts;

    Manual(List<Part> parts) {
        this.parts = List.copyOf(parts);
    }

    /** The manual in the language in use. */
    static Manual load() {
        String language = Texts.language().isImported() ? DEFAULT_LANGUAGE
                : Texts.language().id().replaceFirst("\\.xml$", "");
        List<Part> parts = new ArrayList<>();
        for (String name : PARTS) {
            read(language, name).or(() -> read(DEFAULT_LANGUAGE, name))
                    .ifPresent(text -> parts.add(new Part(name, parse(text))));
        }
        return new Manual(parts);
    }

    private static Optional<String> read(String language, String part) {
        try (InputStream in = Manual.class.getResourceAsStream(FOLDER + language + "/" + part + ".md")) {
            return in == null ? Optional.empty() : Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.warn("ui", "Part of the manual not readable: " + part, e);
            return Optional.empty();
        }
    }

    List<Part> parts() {
        return parts;
    }

    List<Place> places() {
        List<Place> places = new ArrayList<>();
        for (Part part : parts) {
            for (Chapter chapter : part.chapters()) {
                chapter.sections().forEach(section -> places.add(new Place(part, chapter, section)));
            }
        }
        return places;
    }

    Optional<Place> find(String id) {
        return places().stream().filter(place -> place.section().id().equals(id)).findFirst();
    }

    /** The entries that contain every word of {@code query}, those with a word in the title first. */
    List<Place> search(String query) {
        List<String> words = List.of(query.strip().toLowerCase(Locale.ROOT).split("\\s+"));
        if (words.get(0).isEmpty()) {
            return List.of();
        }
        List<Place> inTitle = new ArrayList<>();
        List<Place> inText = new ArrayList<>();
        for (Place place : places()) {
            String title = place.section().title().toLowerCase(Locale.ROOT);
            StringBuilder all = new StringBuilder(title);
            place.section().blocks().forEach(b -> all.append('\n').append(b.text().toLowerCase(Locale.ROOT)));
            if (words.stream().allMatch(word -> all.indexOf(word) >= 0)) {
                (words.stream().anyMatch(title::contains) ? inTitle : inText).add(place);
            }
        }
        inTitle.addAll(inText);
        return inTitle;
    }

    // --- Reading -------------------------------------------------------------------

    static List<Chapter> parse(String text) {
        List<Chapter> chapters = new ArrayList<>();
        StringBuilder open = new StringBuilder();
        BlockType type = BlockType.TEXT;
        for (String raw : (text + "\n\n").split("\\R", -1)) {
            String line = raw.strip();
            Matcher heading = HEADING.matcher(line);
            Matcher step = STEP.matcher(line);
            boolean isHeading = heading.matches();
            BlockType starts = step.matches() ? BlockType.STEP : line.startsWith("- ") ? BlockType.BULLET
                    : line.startsWith("> ") ? BlockType.TIP : null;
            if ((line.isEmpty() || isHeading || starts != null) && !open.isEmpty()) {
                blocks(chapters).add(new Block(type, spans(open.toString())));
                open.setLength(0);
            }
            if (isHeading) {
                Section section = new Section(heading.group(3), labels(heading.group(2)), new ArrayList<>());
                if (heading.group(1).length() == 1) {
                    chapters.add(new Chapter(section.id(), section.title(), new ArrayList<>()));
                }
                chapters.get(chapters.size() - 1).sections().add(section);
            } else if (starts != null) {
                type = starts;
                open.append(starts == BlockType.STEP ? step.group(1) : line.substring(2));
            } else if (!line.isEmpty()) {
                if (open.isEmpty()) {
                    type = BlockType.TEXT;
                } else {
                    open.append(' '); // a paragraph goes on
                }
                open.append(line);
            }
        }
        return chapters;
    }

    /** The blocks of the section being read. */
    private static List<Block> blocks(List<Chapter> chapters) {
        List<Section> sections = chapters.get(chapters.size() - 1).sections();
        return sections.get(sections.size() - 1).blocks();
    }

    private static List<Span> spans(String text) {
        List<Span> spans = new ArrayList<>();
        Matcher matcher = SPAN.matcher(text);
        int end = 0;
        while (matcher.find()) {
            if (matcher.start() > end) {
                spans.add(new Span(SpanType.PLAIN, text.substring(end, matcher.start()), null));
            }
            if (matcher.group(1) != null) {
                spans.add(new Span(SpanType.BOLD, labels(matcher.group(1)), null));
            } else if (matcher.group(2) != null) {
                spans.add(new Span(SpanType.LINK, labels(matcher.group(2)), matcher.group(3)));
            } else {
                spans.add(new Span(SpanType.LABEL, label(matcher.group(4)), null));
            }
            end = matcher.end();
        }
        if (end < text.length()) {
            spans.add(new Span(SpanType.PLAIN, text.substring(end), null));
        }
        return spans;
    }

    private static String labels(String text) {
        return LABEL.matcher(text).replaceAll(m -> Matcher.quoteReplacement(label(m.group(1))));
    }

    /** The text on the screen without the colon of a field label. */
    private static String label(String key) {
        return Texts.get(key).lines().findFirst().orElse(key).replaceFirst("\\s*:$", "");
    }
}
