package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.ui.common.PlaceField;

import java.util.Map;

/**
 * The inputs of a person edit dialog as plain texts (key → value), saved while the dialog is open so they can be
 * restored after a crash. Each part of the dialog writes and reads its own keys below a prefix. Empty values are
 * left out; a missing key reads as empty.
 */
final class EditDraft {

    private final Map<String, String> values;

    EditDraft(Map<String, String> values) {
        this.values = values;
    }

    Map<String, String> values() {
        return values;
    }

    void put(String key, String value) {
        if (value != null && !value.isEmpty()) {
            values.put(key, value);
        }
    }

    void put(String key, boolean value) {
        if (value) {
            values.put(key, "true");
        }
    }

    void put(String key, int value) {
        values.put(key, String.valueOf(value));
    }

    void put(String key, PlaceField.State place) {
        put(key + ".city", place.city());
        put(key + ".country", place.country());
    }

    /** The text, empty if there is none. */
    String text(String key) {
        return values.getOrDefault(key, "");
    }

    /** The value, or {@code null} if there is none. */
    String get(String key) {
        return values.get(key);
    }

    boolean flag(String key) {
        return Boolean.parseBoolean(values.get(key));
    }

    int count(String key) {
        try {
            return Math.max(0, Integer.parseInt(values.getOrDefault(key, "0")));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    PlaceField.State place(String key) {
        return new PlaceField.State(text(key + ".city"), text(key + ".country"));
    }
}
