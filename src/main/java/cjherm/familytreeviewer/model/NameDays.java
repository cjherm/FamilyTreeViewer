package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.texts.Texts;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A name day calendar (name → possible days), loaded from a text file of the application
 * ({@code MM-DD: Name, Name, ...}). Many names have several name days; the user picks the
 * one that applies per person.
 */
public final class NameDays {

    /** One name on one day. */
    public record Entry(String name, MonthDay day) {
    }

    /** The bundled name day calendars. */
    public enum Calendar {
        POLISH("nameDays.polish", "/cjherm/familytreeviewer/namedays/pl.txt", "nameDays.polishSource");

        private final String title;
        private final String resource;
        private final String source;

        /** @param title text key of the name, @param source text key of the source attribution */
        Calendar(String title, String resource, String source) {
            this.title = title;
            this.resource = resource;
            this.source = source;
        }

        public String title() {
            return Texts.get(title);
        }

        /** Source attribution for display. */
        public String source() {
            return Texts.get(source);
        }

        @Override
        public String toString() {
            return title();
        }
    }

    private static final Map<Calendar, NameDays> LOADED = new EnumMap<>(Calendar.class);

    private final List<Entry> entries;

    NameDays(List<Entry> entries) {
        this.entries = entries.stream()
                .sorted(Comparator.comparing((Entry e) -> normalize(e.name())).thenComparing(Entry::day))
                .toList();
    }

    /** A bundled calendar (source in the header of each file under {@code namedays/}). */
    public static synchronized NameDays of(Calendar calendar) {
        return LOADED.computeIfAbsent(calendar, c -> load(c.resource));
    }

    /** The Polish calendar. */
    public static NameDays polish() {
        return of(Calendar.POLISH);
    }

    static NameDays load(String resource) {
        List<Entry> entries = new ArrayList<>();
        try (InputStream in = NameDays.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException(Texts.get("nameDays.listMissing", resource));
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null; ) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int colon = line.indexOf(':');
                String[] date = line.substring(0, colon).split("-");
                MonthDay day = MonthDay.of(Integer.parseInt(date[0]), Integer.parseInt(date[1]));
                for (String name : line.substring(colon + 1).split(",")) {
                    if (!name.isBlank()) {
                        entries.add(new Entry(name.strip(), day));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new NameDays(entries);
    }

    /** All entries, sorted by name (without accents) and day. */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * Entries whose name starts with the search text; case and Polish special characters are
     * ignored ("jozef" finds "Józef", "lukasz" finds "Łukasz").
     */
    public List<Entry> search(String query) {
        String q = normalize(query == null ? "" : query.strip());
        if (q.isEmpty()) {
            return entries;
        }
        return entries.stream().filter(e -> normalize(e.name()).startsWith(q)).toList();
    }

    /** The days on which exactly this name is in the calendar (compared without accents). */
    public List<MonthDay> daysOf(String name) {
        String n = normalize(name);
        return entries.stream().filter(e -> normalize(e.name()).equals(n)).map(Entry::day).toList();
    }

    static String normalize(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace('ł', 'l');
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
