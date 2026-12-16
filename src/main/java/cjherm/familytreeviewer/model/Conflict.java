package cjherm.familytreeviewer.model;

import java.util.List;

/**
 * Contradiction between a person's "known: none" flag and existing entries.
 *
 * @param type   which flag is affected
 * @param person the person with the flag
 * @param others the contradicting entries: for {@link Type#NO_CHILDREN} the recorded
 *               children, for {@link Type#NO_SIBLINGS} the recorded siblings
 */
public record Conflict(Type type, Person person, List<Person> others) {

    public enum Type {
        /** "No children", but children are recorded. */
        NO_CHILDREN,
        /** "No siblings", but the parents have more children. */
        NO_SIBLINGS
    }

    public Conflict {
        others = List.copyOf(others);
    }

    /** How a conflict is resolved when saving. */
    public enum Resolution {
        /** The "none" flag is right: contradicting links are removed. */
        FLAG_IS_RIGHT,
        /** The existing entries are right: the "none" flag is not set. */
        ENTRIES_ARE_RIGHT,
        /** Both stay; the conflict is shown. */
        KEEP_BOTH
    }
}
