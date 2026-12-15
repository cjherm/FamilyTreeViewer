package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Family {

    static final String ENGAGEMENT_TAG = "ENGA";
    static final String MARRIAGE_TAG = "MARR";
    static final String DIVORCE_TAG = "DIV";

    private final GedcomNode node;
    private final String id;
    private Person husband;
    private Person wife;
    private final List<Person> children = new ArrayList<>();

    Family(GedcomNode node) {
        this.node = node;
        this.id = node.getXref();
    }

    public GedcomNode getNode() {
        return node;
    }

    public String getId() {
        return id;
    }

    // Ereignisse werden bei jedem Aufruf aus dem Knoten gelesen, damit Bearbeiten und
    // Rückgängig (beide ändern den Knoten) sofort sichtbar sind.

    /** Heirat, oder {@code null}. */
    public Event getMarriage() {
        return Event.from(node.child(MARRIAGE_TAG).orElse(null));
    }

    /** Verlobung, oder {@code null}. */
    public Event getEngagement() {
        return Event.from(node.child(ENGAGEMENT_TAG).orElse(null));
    }

    /** Scheidung, oder {@code null}; auch ohne Datum und Ort, wenn nur „geschieden“ bekannt ist. */
    public Event getDivorce() {
        return Event.from(node.child(DIVORCE_TAG).orElse(null));
    }

    public boolean isDivorced() {
        return node.child(DIVORCE_TAG).isPresent();
    }

    public Person getHusband() {
        return husband;
    }

    public Person getWife() {
        return wife;
    }

    public List<Person> getChildren() {
        return Collections.unmodifiableList(children);
    }

    /** Der andere Partner aus Sicht von {@code person}, oder {@code null}. */
    public Person getPartnerOf(Person person) {
        if (person == husband) {
            return wife;
        }
        if (person == wife) {
            return husband;
        }
        return null;
    }

    void setHusband(Person husband) {
        this.husband = husband;
    }

    void setWife(Person wife) {
        this.wife = wife;
    }

    void addChild(Person child) {
        children.add(child);
    }

    void clearMembers() {
        husband = null;
        wife = null;
        children.clear();
    }

    /** Kinder dieser Familie, die „Keine Geschwister“ angegeben haben, obwohl es weitere gibt. */
    public List<Person> getNoSiblingsConflicts() {
        if (children.size() < 2) {
            return List.of();
        }
        return children.stream().filter(Person::hasNoSiblingsFlag).toList();
    }

    boolean hasNoSiblingsConflict() {
        return !getNoSiblingsConflicts().isEmpty();
    }
}
