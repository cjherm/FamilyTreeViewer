package cjherm.familytreeviewer.model;

/** Sex of a person as stored in GEDCOM ({@code M}, {@code F}; anything else is unknown). */
public enum Sex {
    MALE, FEMALE, UNKNOWN;

    static Sex fromGedcom(String value) {
        if (value == null) {
            return UNKNOWN;
        }
        return switch (value.trim().toUpperCase()) {
            case "M" -> MALE;
            case "F" -> FEMALE;
            default -> UNKNOWN;
        };
    }

    String toGedcom() {
        return switch (this) {
            case MALE -> "M";
            case FEMALE -> "F";
            case UNKNOWN -> "U";
        };
    }
}
