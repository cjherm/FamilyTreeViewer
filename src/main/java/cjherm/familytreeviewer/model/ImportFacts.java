package cjherm.familytreeviewer.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Compares single values of a person here and in a chronicle to import. */
final class ImportFacts {

    /** What the imported value is, compared with the own one. */
    enum Relation {
        SAME,
        /** Missing or less precise. */
        LESS,
        /** Missing here, or more precise. */
        MORE,
        DIFFERENT
    }

    /** "About 1920" may also be a few years earlier or later. */
    private static final int ABOUT_YEARS = 2;
    /** Dates of birth known less precisely than this are no evidence that two persons are the same. */
    private static final int MAX_BIRTH_YEARS = 5;

    private ImportFacts() {
    }

    static String normal(String text) {
        return text == null ? "" : text.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static Relation texts(String own, String other) {
        Relation missing = missing(own, other);
        return missing != null ? missing : normal(own).equals(normal(other)) ? Relation.SAME : Relation.DIFFERENT;
    }

    /** {@code 1920} and {@code 14 MAR 1920} do not contradict each other: the second is more precise. */
    static Relation dates(String own, String other) {
        Relation text = texts(own, other);
        if (text != Relation.DIFFERENT) {
            return text;
        }
        Range a = range(own);
        Range b = range(other);
        if (a == null || b == null) {
            return Relation.DIFFERENT;
        }
        boolean otherInside = a.contains(b);
        boolean ownInside = b.contains(a);
        return otherInside && ownInside ? Relation.SAME
                : otherInside ? Relation.MORE : ownInside ? Relation.LESS : Relation.DIFFERENT;
    }

    /** "Stuttgart" and "Stuttgart, Baden-Württemberg, Germany" do not contradict each other. */
    static Relation places(String own, String other) {
        Relation text = texts(own, other);
        if (text != Relation.DIFFERENT) {
            return text;
        }
        List<String> a = parts(own);
        List<String> b = parts(other);
        if (a.isEmpty() || b.isEmpty() || !a.get(0).equals(b.get(0))) {
            return Relation.DIFFERENT;
        }
        return a.equals(b) ? Relation.SAME : inOrder(a, b) ? Relation.MORE : inOrder(b, a) ? Relation.LESS
                : Relation.DIFFERENT;
    }

    private static List<String> parts(String place) {
        return Arrays.stream(normal(place).split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /** Whether all parts of {@code few} appear in {@code many} in the same order. */
    private static boolean inOrder(List<String> few, List<String> many) {
        int found = 0;
        for (String part : many) {
            if (found < few.size() && few.get(found).equals(part)) {
                found++;
            }
        }
        return found == few.size();
    }

    private static Relation missing(String own, String other) {
        boolean noOwn = own == null || own.isBlank();
        boolean noOther = other == null || other.isBlank();
        return noOwn && noOther ? Relation.SAME : noOther ? Relation.LESS : noOwn ? Relation.MORE : null;
    }

    private record Range(LocalDate from, LocalDate to) {
        boolean contains(Range other) {
            return !from.isAfter(other.from) && !to.isBefore(other.to);
        }
    }

    private static Range range(String date) {
        Age.Span span = Age.Span.parse(date);
        if (span == null) {
            return null;
        }
        int about = span.approx() ? ABOUT_YEARS : 0;
        return new Range(span.earliest() == null ? LocalDate.MIN : span.earliest().minusYears(about),
                span.latest() == null ? LocalDate.MAX : span.latest().plusYears(about));
    }

    // --- Dates of birth as evidence -----------------------------------------------

    enum Births { FIT, UNKNOWN, DIFFERENT }

    static Births births(Person own, Person other) {
        Range a = birth(own);
        Range b = birth(other);
        if (a == null || b == null) {
            return Births.UNKNOWN;
        }
        return a.contains(b) || b.contains(a) ? Births.FIT : Births.DIFFERENT;
    }

    /** Whether different dates of birth are too close for two children of the same parents. */
    static boolean birthsClose(Person own, Person other) {
        Range a = birth(own);
        Range b = birth(other);
        if (a == null || b == null) {
            return true;
        }
        long gap = a.to.isBefore(b.from) ? ChronoUnit.DAYS.between(a.to, b.from)
                : b.to.isBefore(a.from) ? ChronoUnit.DAYS.between(b.to, a.from) : 0;
        return gap < 270;
    }

    private static Range birth(Person person) {
        Event birth = person.getBirth();
        Range range = birth == null ? null : range(birth.date());
        return range == null || range.from.equals(LocalDate.MIN) || range.to.equals(LocalDate.MAX)
                || ChronoUnit.YEARS.between(range.from, range.to) > MAX_BIRTH_YEARS ? null : range;
    }
}
