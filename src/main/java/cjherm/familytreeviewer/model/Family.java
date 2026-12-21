package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A family from the GEDCOM file ({@code FAM} record): two partners (either may be missing), their children and the
 * events of the partnership (engagement, marriage, divorce). Reads from its node; the links to the persons are set
 * by {@link FamilyTree}.
 */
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

    GedcomNode getNode() {
        return node;
    }

    public String getId() {
        return id;
    }

    // Events are read from the node on every call, so that editing and
    // undo (both change the node) are visible right away.

    /** Marriage, or {@code null}. */
    public Event getMarriage() {
        return Event.from(node.child(MARRIAGE_TAG).orElse(null));
    }

    /** Engagement, or {@code null}. */
    public Event getEngagement() {
        return Event.from(node.child(ENGAGEMENT_TAG).orElse(null));
    }

    /** Divorce, or {@code null}; also without date and place if only "divorced" is known. */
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

    /** The children in the order of the file (GEDCOM {@code CHIL} lines). */
    public List<Person> getChildren() {
        return Collections.unmodifiableList(children);
    }

    /** The children by birth date, the oldest first; children without a birth date last, in the file's order. */
    public List<Person> getChildrenInBirthOrder() {
        return Person.sortByBirth(children);
    }

    /** The other partner from the point of view of {@code person}, or {@code null}. */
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

    /** Children of this family who are flagged "no siblings" although there are more. */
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
