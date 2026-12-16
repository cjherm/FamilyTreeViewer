package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import javafx.util.StringConverter;

/** Texts of the bundled name day calendars. */
public final class NameDayCalendars {

    private NameDayCalendars() {
    }

    public static String title(NameDays.Calendar calendar) {
        return switch (calendar) {
            case POLISH -> Texts.get("nameDays.polish");
        };
    }

    /** Source attribution for display. */
    public static String source(NameDays.Calendar calendar) {
        return switch (calendar) {
            case POLISH -> Texts.get("nameDays.polishSource");
        };
    }

    /** Shows the title in a choice list. */
    public static StringConverter<NameDays.Calendar> converter() {
        return new StringConverter<>() {
            @Override
            public String toString(NameDays.Calendar calendar) {
                return calendar == null ? "" : title(calendar);
            }

            @Override
            public NameDays.Calendar fromString(String text) {
                return null;
            }
        };
    }
}
