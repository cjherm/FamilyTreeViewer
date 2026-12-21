package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.scene.Node;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.List;

import static cjherm.familytreeviewer.ui.person.PersonViewParts.addRow;
import static cjherm.familytreeviewer.ui.person.PersonViewParts.conflictLabel;
import static cjherm.familytreeviewer.ui.person.PersonViewParts.grid;
import static cjherm.familytreeviewer.ui.person.PersonViewParts.known;
import static cjherm.familytreeviewer.ui.person.PersonViewParts.text;

/**
 * The sections of the person page about the family: parents, siblings, partners and children, each relative as
 * a link and contradictions to the "no children"/"no siblings" flags in red.
 */
final class FamilySections {

    private final PersonViewParts parts;

    FamilySections(PersonViewParts parts) {
        this.parts = parts;
    }

    Node parents(Person person) {
        GridPane grid = grid();
        int row = 0;
        for (Family family : person.getParentFamilies()) {
            if (family.getHusband() != null) {
                row = addRow(grid, row, Texts.get("personView.father"), parentEntry(family.getHusband()));
            }
            if (family.getWife() != null) {
                row = addRow(grid, row, Texts.get("personView.mother"), parentEntry(family.getWife()));
            }
        }
        return grid;
    }

    /** Parent; red with a conflict link if they are flagged "Has no children". */
    private Node parentEntry(Person parent) {
        if (!parent.hasNoChildrenFlag()) {
            return parts.personLink(parent);
        }
        return new VBox(2, parts.conflictPersonLink(parent), parts.conflictLink(parent,
                Texts.get("personView.parentSaysNoChildren", PersonFormat.fullName(parent))));
    }

    Node siblings(Person person) {
        List<Person> siblings = person.getSiblings();
        if (siblings.isEmpty()) {
            return known(Texts.get("conflict.flag.siblings")); // only shown with the flag
        }
        VBox box = new VBox(2);
        siblings.forEach(s -> box.getChildren().add(parts.personLink(s)));
        if (person.hasNoSiblingsFlag()) {
            box.getChildren().add(conflictLabel(Texts.get("conflict.flag.siblings")));
            for (Person parent : person.getNoSiblingsConflicts()) {
                box.getChildren().add(parts.conflictLink(parent,
                        Texts.get("personView.parentSaysMoreChildren", PersonFormat.fullName(parent))));
            }
        }
        return box;
    }

    Node partnersAndChildren(Person person) {
        VBox box = new VBox(12);
        List<Person> childConflicts = person.getNoChildrenConflicts();
        if (person.hasNoChildrenFlag()) {
            box.getChildren().add(childConflicts.isEmpty()
                    ? known(Texts.get("conflict.flag.children"))
                    : conflictLabel(Texts.get("conflict.flag.children")));
        }
        for (Family family : person.getSpouseFamilies()) {
            List<PersonRows.FamilyRow> rows = PersonRows.familyRows(person, family);
            if (rows.isEmpty()) {
                continue; // a family without partner, events and children shows nothing
            }
            GridPane grid = grid();
            int row = 0;
            for (PersonRows.FamilyRow familyRow : rows) {
                row = switch (familyRow) {
                    case PARTNER -> addRow(grid, row, Texts.get("personView.partner"),
                            parts.personLink(family.getPartnerOf(person)));
                    case ENGAGEMENT -> parts.addEvent(grid, row, Texts.get("event.engagement"), family.getEngagement());
                    case MARRIAGE -> parts.addEvent(grid, row, Texts.get("event.marriage"), family.getMarriage());
                    case DIVORCE -> addRow(grid, row, Texts.get("event.divorce"),
                            PersonRows.recorded(family.getDivorce())
                                    ? parts.eventNode(Texts.get("event.divorce"), family.getDivorce())
                                    : text(Texts.get("event.divorced")));
                    case CHILDREN -> addRow(grid, row, Texts.get("personView.children"),
                            children(family, childConflicts));
                };
            }
            box.getChildren().add(grid);
        }
        return box;
    }

    /** The children of a partnership; "none" if there are none (only shown with the "no children" flag). */
    private Node children(Family family, List<Person> childConflicts) {
        VBox children = new VBox(2);
        List<Person> siblingConflicts = family.getNoSiblingsConflicts();
        for (Person child : family.getChildrenInBirthOrder()) {
            boolean conflict = childConflicts.contains(child) || siblingConflicts.contains(child);
            children.getChildren().add(conflict ? parts.conflictPersonLink(child) : parts.personLink(child));
            if (childConflicts.contains(child)) {
                children.getChildren().add(parts.conflictLink(child, Texts.get("personView.contradictsNoChildren")));
            }
            if (siblingConflicts.contains(child)) {
                children.getChildren().add(parts.conflictLink(child,
                        Texts.get("personView.childSaysNoSiblings", PersonFormat.fullName(child))));
            }
        }
        if (children.getChildren().isEmpty()) {
            children.getChildren().add(known(Texts.get("personView.none")));
        }
        return children;
    }
}
