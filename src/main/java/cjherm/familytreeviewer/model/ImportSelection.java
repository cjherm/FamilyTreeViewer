package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What an import adds and changes for the chosen persons, worked out by {@link ImportComparison#select}. Nothing in it
 * points to a record that is left out.
 * <ul>
 *   <li>A family comes along with two members who are chosen or already here, or with one chosen partner if it has data
 *       of its own (e.g. the marriage); the other members are missing in it.</li>
 *   <li>Notes, sources and other shared records come along if something chosen points to them.</li>
 *   <li>A medium comes along if a chosen person is tagged on it or has the portrait from it.</li>
 * </ul>
 */
public final class ImportSelection {

    /** A change of a record that is already here. */
    interface Change {
        /** The record that changes (kept for undo before). */
        GedcomNode root();
    }

    /** Adds a line of the other chronicle below {@code parent}. */
    record Add(GedcomNode root, GedcomNode parent, GedcomNode line) implements Change {
    }

    /**
     * Replaces the value of a line by the one of the other chronicle. Own details below it stay, except those that
     * belong to a contradicting value (see {@code otherValue}).
     *
     * @param otherValue whether the values contradict, so that e.g. the coordinates of the old place are wrong
     */
    record Replace(GedcomNode root, GedcomNode target, GedcomNode line, boolean otherValue) implements Change {
    }

    /** Adds a pointer to a record of the other chronicle (its identifier there). */
    record Link(GedcomNode root, String tag, String otherId) implements Change {
    }

    /** Removes the pointers to a record that is already here. */
    record Unlink(GedcomNode root, String tag, String ownId) implements Change {
    }

    /**
     * Gives a line here a value the user entered.
     *
     * @param value in GEDCOM format (a name as {@code Given /Surname/}, a birth name only the surname);
     *              {@code null} leaves it empty
     */
    record SetValue(GedcomNode root, GedcomNode target, String value) implements Change {
    }

    private final List<GedcomNode> records;
    private final ChronicleData data;
    private final Map<String, String> existing;
    private final List<Change> changes;
    private final Set<String> merged;
    private final int persons;
    private final int families;
    private final int lostLinks;
    private final int chosen;
    private final boolean linked;

    /**
     * @param merged identifiers of the persons already here who get more data
     * @param chosen number of chosen persons
     * @param linked whether some of the other chronicle's persons are already here
     */
    ImportSelection(List<GedcomNode> records, ChronicleData data, Map<String, String> existing, List<Change> changes,
                    Set<String> merged, int lostLinks, int chosen, boolean linked) {
        this.records = records;
        this.data = data;
        this.existing = existing;
        this.changes = changes;
        this.merged = merged;
        this.persons = count(records, "INDI");
        this.families = count(records, "FAM");
        this.lostLinks = lostLinks;
        this.chosen = chosen;
        this.linked = linked;
    }

    private static int count(List<GedcomNode> records, String tag) {
        return (int) records.stream().filter(r -> r.getTag().equals(tag)).count();
    }

    /** What belongs to the chosen persons ({@code null}: everything), without a look at what is already here. */
    static ImportSelection of(List<GedcomNode> records, ChronicleData data, Set<String> chosen) {
        return ImportComparison.of(FamilyTree.of(List.of()), records, data).select(chosen, Set.of());
    }

    /** The records to add, with the identifiers of the other chronicle. */
    public List<GedcomNode> records() {
        return records;
    }

    /** The media and portraits to import, with the identifiers of the other chronicle. */
    public ChronicleData data() {
        return data;
    }

    /** Identifiers of the other chronicle → identifiers of the records already here that stand for them. */
    Map<String, String> existing() {
        return existing;
    }

    List<Change> changes() {
        return changes;
    }

    /** Whether nothing would be added or changed, e.g. if the own value stays in all contradictions. */
    public boolean isEmpty() {
        return records.isEmpty() && changes.isEmpty() && data.getMediaItems().isEmpty();
    }

    /** Number of chosen persons: new ones, and those already here for whom there is more or something contradicts. */
    public int chosen() {
        return chosen;
    }

    /** Whether some persons of the other chronicle are already here, so that the new ones are linked with them. */
    public boolean linked() {
        return linked;
    }

    /** Number of new persons. */
    public int persons() {
        return persons;
    }

    /** Number of persons already here who get more data. */
    public int merged() {
        return merged.size();
    }

    Set<String> mergedIds() {
        return merged;
    }

    /** Number of new families. */
    public int families() {
        return families;
    }

    /** Number of media files. */
    public int media() {
        return data.getMediaItems().size();
    }

    /** Pairs of a chosen person and a partner, parent or child who is neither chosen nor already here. */
    public int lostLinks() {
        return lostLinks;
    }
}
