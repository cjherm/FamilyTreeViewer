package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Family {

    private final GedcomNode node;
    private final String id;
    private final Event marriage;
    private Person husband;
    private Person wife;
    private final List<Person> children = new ArrayList<>();

    Family(GedcomNode node) {
        this.node = node;
        this.id = node.getXref();
        this.marriage = Event.from(node.child("MARR").orElse(null));
    }

    public GedcomNode getNode() {
        return node;
    }

    public String getId() {
        return id;
    }

    public Event getMarriage() {
        return marriage;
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
}
