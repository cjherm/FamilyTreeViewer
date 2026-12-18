package cjherm.familytreeviewer.model;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Suggestions for typing names, taken from the names already in the chronicle. */
public final class NameSuggestions {

    /** At most this many suggestions are offered at once. */
    public static final int MAX = 8;

    private NameSuggestions() {
    }

    /**
     * All surnames and birth surnames of the persons, each once (the first spelling wins when names differ only in
     * case), the most frequent first, then alphabetically.
     */
    public static List<String> surnames(Collection<Person> persons) {
        Map<String, String> spelling = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Person person : persons) {
            count(person.getSurname(), spelling, counts);
            count(person.getBirthSurname(), spelling, counts);
        }
        return counts.keySet().stream()
                .sorted(Comparator.comparing((String key) -> -counts.get(key))
                        .thenComparing(key -> key))
                .map(spelling::get)
                .toList();
    }

    private static void count(String name, Map<String, String> spelling, Map<String, Integer> counts) {
        if (name == null || name.isBlank()) {
            return;
        }
        String trimmed = name.trim();
        String key = NameDays.normalize(trimmed);
        spelling.putIfAbsent(key, trimmed);
        counts.merge(key, 1, Integer::sum);
    }

    /**
     * The names starting with the typed text (ignoring case and accents), in the order of {@code names}, at most
     * {@link #MAX}. Nothing for an empty text, and nothing when the text already is one of the names: then there is
     * nothing left to suggest.
     */
    public static List<String> matching(List<String> names, String typed) {
        if (typed == null || typed.isBlank()) {
            return List.of();
        }
        String prefix = NameDays.normalize(typed.trim());
        if (names.stream().anyMatch(n -> NameDays.normalize(n).equals(prefix))) {
            return List.of();
        }
        return names.stream()
                .filter(n -> NameDays.normalize(n).startsWith(prefix))
                .limit(MAX)
                .toList();
    }
}
