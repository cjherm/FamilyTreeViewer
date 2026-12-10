package de.familytreeviewer.model;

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
 * Ein Namenstagskalender (Name → mögliche Tage), geladen aus einer Textdatei der Anwendung
 * ({@code MM-TT: Name, Name, ...}). Viele Namen haben mehrere Namenstage; welcher gilt,
 * wählt der Nutzer pro Person selbst.
 */
public final class NameDays {

    /** Ein Name an einem Tag. */
    public record Entry(String name, MonthDay day) {
    }

    /** Die mitgelieferten Namenstagskalender. */
    public enum Calendar {
        POLISH("Polnisch", "/de/familytreeviewer/namedays/pl.txt",
                "Wikipedia, „Name days in Poland“ (CC BY-SA 4.0), bereinigt");

        private final String title;
        private final String resource;
        private final String source;

        Calendar(String title, String resource, String source) {
            this.title = title;
            this.resource = resource;
            this.source = source;
        }

        public String title() {
            return title;
        }

        /** Quellenangabe für die Anzeige. */
        public String source() {
            return source;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private static final Map<Calendar, NameDays> LOADED = new EnumMap<>(Calendar.class);

    private final List<Entry> entries;

    NameDays(List<Entry> entries) {
        this.entries = entries.stream()
                .sorted(Comparator.comparing((Entry e) -> normalize(e.name())).thenComparing(Entry::day))
                .toList();
    }

    /** Ein mitgelieferter Kalender (Quelle jeweils im Kopf der Datei unter {@code namedays/}). */
    public static synchronized NameDays of(Calendar calendar) {
        return LOADED.computeIfAbsent(calendar, c -> load(c.resource));
    }

    /** Der polnische Kalender. */
    public static NameDays polish() {
        return of(Calendar.POLISH);
    }

    static NameDays load(String resource) {
        List<Entry> entries = new ArrayList<>();
        try (InputStream in = NameDays.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Namenstagsliste fehlt: " + resource);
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

    /** Alle Einträge, nach Name (ohne Akzente) und Tag sortiert. */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * Einträge, deren Name mit dem Suchtext beginnt; Groß-/Kleinschreibung und polnische
     * Sonderzeichen werden ignoriert („jozef“ findet „Józef“, „lukasz“ findet „Łukasz“).
     */
    public List<Entry> search(String query) {
        String q = normalize(query == null ? "" : query.strip());
        if (q.isEmpty()) {
            return entries;
        }
        return entries.stream().filter(e -> normalize(e.name()).startsWith(q)).toList();
    }

    /** Die Tage, an denen genau dieser Name im Kalender steht (ohne Akzente verglichen). */
    public List<MonthDay> daysOf(String name) {
        String n = normalize(name);
        return entries.stream().filter(e -> normalize(e.name()).equals(n)).map(Entry::day).toList();
    }

    static String normalize(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace('ł', 'l');
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
