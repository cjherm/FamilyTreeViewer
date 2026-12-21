package cjherm.familytreeviewer.model;

/**
 * The Chronicle Preferences: settings that belong to one family tree rather than to the program (user's wish
 * 2026-12-21), stored in the chronicle's GEDCOM header as own fields ({@code _FTV_NAMEDAYS},
 * {@code _FTV_NAMEDAY_CALENDAR}, {@code _FTV_MEDIA}), so they travel with the file and older program versions keep
 * them.
 *
 * @param nameDays whether name days are used in this chronicle
 * @param calendar the name day calendar
 * @param media    what happens to added media files
 */
public record ChroniclePreferences(boolean nameDays, NameDays.Calendar calendar, MediaStorage media) {

    public ChroniclePreferences {
        if (calendar == null || media == null) {
            throw new IllegalArgumentException("calendar and media are required");
        }
    }

    /** With the default for media: copied into the chronicle's folder. */
    public ChroniclePreferences(boolean nameDays, NameDays.Calendar calendar) {
        this(nameDays, calendar, MediaStorage.COPY);
    }
}
