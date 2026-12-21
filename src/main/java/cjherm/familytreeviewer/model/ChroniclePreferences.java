package cjherm.familytreeviewer.model;

/**
 * The Chronicle Preferences: settings that belong to one family tree rather than to the program (user's wish
 * 2026-12-21), stored in the chronicle's GEDCOM header as own fields ({@code _FTV_NAMEDAYS},
 * {@code _FTV_NAMEDAY_CALENDAR}), so they travel with the file and older program versions keep them.
 *
 * @param nameDays whether name days are used in this chronicle
 * @param calendar the name day calendar
 */
public record ChroniclePreferences(boolean nameDays, NameDays.Calendar calendar) {

    public ChroniclePreferences {
        if (calendar == null) {
            throw new IllegalArgumentException("calendar is required");
        }
    }
}
