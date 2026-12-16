package cjherm.familytreeviewer.gedcom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * One line of a GEDCOM file including its sub-lines.
 * <p>
 * The whole file is kept as a tree of these nodes, so that saving later also keeps data
 * the application does not (yet) evaluate.
 */
public final class GedcomNode {

    private final int level;
    private final String xref;
    private final String tag;
    private String value;
    private final List<GedcomNode> children = new ArrayList<>();

    public GedcomNode(int level, String xref, String tag, String value) {
        this.level = level;
        this.xref = xref;
        this.tag = tag;
        this.value = value == null ? "" : value;
    }

    public int getLevel() {
        return level;
    }

    /** Identifier of the record, e.g. {@code @I1@}, or {@code null}. */
    public String getXref() {
        return xref;
    }

    public String getTag() {
        return tag;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value == null ? "" : value;
    }

    public List<GedcomNode> getChildren() {
        return Collections.unmodifiableList(children);
    }

    /** Appends a finished sub-line (when reading); its level must match. */
    public void addChild(GedcomNode child) {
        if (child.level != level + 1) {
            throw new IllegalArgumentException("Level does not match: " + child);
        }
        children.add(child);
    }

    /** Appends a new sub-line and returns it. */
    public GedcomNode addChild(String tag, String value) {
        return insertChild(children.size(), tag, value);
    }

    /** Inserts a new sub-line at the given position and returns it. */
    public GedcomNode insertChild(int index, String tag, String value) {
        GedcomNode child = new GedcomNode(level + 1, null, tag, value);
        children.add(Math.min(index, children.size()), child);
        return child;
    }

    public void removeChild(GedcomNode child) {
        children.remove(child);
    }

    /** Deep copy of this node including all sub-lines (e.g. for undo). */
    public GedcomNode deepCopy() {
        GedcomNode copy = new GedcomNode(level, xref, tag, value);
        for (GedcomNode child : children) {
            copy.children.add(child.deepCopy());
        }
        return copy;
    }

    /**
     * Resets value and sub-lines to the state of {@code snapshot}. The node itself stays the
     * same object, so references to it remain valid.
     */
    public void restoreFrom(GedcomNode snapshot) {
        if (!tag.equals(snapshot.tag) || level != snapshot.level) {
            throw new IllegalArgumentException("Snapshot does not match " + this);
        }
        value = snapshot.value;
        children.clear();
        for (GedcomNode child : snapshot.children) {
            children.add(child.deepCopy());
        }
    }

    /** First sub-line with the tag; appended if it is missing. */
    public GedcomNode getOrCreateChild(String tag) {
        return child(tag).orElseGet(() -> addChild(tag, ""));
    }

    /**
     * Sets the value of the first sub-line with the tag (creating it if needed).
     * An empty value removes the sub-line unless it has sub-lines of its own.
     */
    public void setChildValue(String tag, String value) {
        if (value == null || value.isBlank()) {
            child(tag).filter(c -> c.children.isEmpty()).ifPresent(children::remove);
        } else {
            getOrCreateChild(tag).setValue(value.trim());
        }
    }

    /** First sub-line with the given tag. */
    public Optional<GedcomNode> child(String tag) {
        return children.stream().filter(c -> c.tag.equals(tag)).findFirst();
    }

    /** All sub-lines with the given tag. */
    public List<GedcomNode> children(String tag) {
        return children.stream().filter(c -> c.tag.equals(tag)).toList();
    }

    /** Value of the first sub-line with the tag, or {@code null}. */
    public String childValue(String tag) {
        return child(tag).map(GedcomNode::getValue).filter(v -> !v.isBlank()).orElse(null);
    }

    @Override
    public String toString() {
        return level + (xref != null ? " " + xref : "") + " " + tag + (value.isEmpty() ? "" : " " + value);
    }
}
