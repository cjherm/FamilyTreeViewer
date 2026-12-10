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

    public void setValue(String value) {
        this.value = value == null ? "" : value;
    }

    public List<GedcomNode> getChildren() {
        return Collections.unmodifiableList(children);
    }

    /** Hängt eine fertige Unterzeile an (beim Einlesen); ihre Ebene muss passen. */
    public void addChild(GedcomNode child) {
        if (child.level != level + 1) {
            throw new IllegalArgumentException("Ebene passt nicht: " + child);
        }
        children.add(child);
    }

    /** Hängt eine neue Unterzeile an und gibt sie zurück. */
    public GedcomNode addChild(String tag, String value) {
        return insertChild(children.size(), tag, value);
    }

    /** Fügt eine neue Unterzeile an der angegebenen Position ein und gibt sie zurück. */
    public GedcomNode insertChild(int index, String tag, String value) {
        GedcomNode child = new GedcomNode(level + 1, null, tag, value);
        children.add(Math.min(index, children.size()), child);
        return child;
    }

    public void removeChild(GedcomNode child) {
        children.remove(child);
    }

    /** Tiefe Kopie dieses Knotens samt aller Unterzeilen (z. B. für Rückgängig). */
    public GedcomNode deepCopy() {
        GedcomNode copy = new GedcomNode(level, xref, tag, value);
        for (GedcomNode child : children) {
            copy.children.add(child.deepCopy());
        }
        return copy;
    }

    /**
     * Setzt Wert und Unterzeilen auf den Stand von {@code snapshot} zurück. Der Knoten
     * selbst bleibt dasselbe Objekt, damit Verweise darauf gültig bleiben.
     */
    public void restoreFrom(GedcomNode snapshot) {
        if (!tag.equals(snapshot.tag) || level != snapshot.level) {
            throw new IllegalArgumentException("Snapshot passt nicht zu " + this);
        }
        value = snapshot.value;
        children.clear();
        for (GedcomNode child : snapshot.children) {
            children.add(child.deepCopy());
        }
    }

    /** Erste Unterzeile mit dem Tag; wird angehängt, falls sie fehlt. */
    public GedcomNode getOrCreateChild(String tag) {
        return child(tag).orElseGet(() -> addChild(tag, ""));
    }

    /**
     * Setzt den Wert der ersten Unterzeile mit dem Tag (legt sie bei Bedarf an).
     * Ein leerer Wert entfernt die Unterzeile, sofern sie keine eigenen Unterzeilen hat.
     */
    public void setChildValue(String tag, String value) {
        if (value == null || value.isBlank()) {
            child(tag).filter(c -> c.children.isEmpty()).ifPresent(children::remove);
        } else {
            getOrCreateChild(tag).setValue(value.trim());
        }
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
