package de.familytreeviewer.gedcom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Eine Zeile einer GEDCOM-Datei samt ihrer Unterzeilen.
 * <p>
 * Die Datei wird vollständig als Baum dieser Knoten gehalten, damit beim späteren
 * Speichern auch Angaben erhalten bleiben, die die Anwendung (noch) nicht auswertet.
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

    /** Kennung des Datensatzes, z. B. {@code @I1@}, oder {@code null}. */
    public String getXref() {
        return xref;
    }

    public String getTag() {
        return tag;
    }

    public String getValue() {
        return value;
    }

    void setValue(String value) {
        this.value = value;
    }

    public List<GedcomNode> getChildren() {
        return Collections.unmodifiableList(children);
    }

    void addChild(GedcomNode child) {
        children.add(child);
    }

    /** Erste Unterzeile mit dem angegebenen Tag. */
    public Optional<GedcomNode> child(String tag) {
        return children.stream().filter(c -> c.tag.equals(tag)).findFirst();
    }

    /** Alle Unterzeilen mit dem angegebenen Tag. */
    public List<GedcomNode> children(String tag) {
        return children.stream().filter(c -> c.tag.equals(tag)).toList();
    }

    /** Wert der ersten Unterzeile mit dem Tag, oder {@code null}. */
    public String childValue(String tag) {
        return child(tag).map(GedcomNode::getValue).filter(v -> !v.isBlank()).orElse(null);
    }

    @Override
    public String toString() {
        return level + (xref != null ? " " + xref : "") + " " + tag + (value.isEmpty() ? "" : " " + value);
    }
}
