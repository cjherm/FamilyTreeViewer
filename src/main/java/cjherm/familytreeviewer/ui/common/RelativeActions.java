package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adding relatives of a person and deleting a person, offered on the person page and in the family tree; the main
 * window does the work (edit dialog, undo step).
 */
public interface RelativeActions {

    /** Adds a new person related to {@code relative} (asks for the details first). */
    void add(Person relative, FamilyTree.Relation relation);

    /** Adds a new person without relatives (asks for the details first). */
    void addUnrelated();

    /** Deletes the person after asking. */
    void delete(Person person);

    /**
     * Menu items "Add father …" to "Add sibling …" for the person; father and mother only while they are missing.
     */
    static List<MenuItem> addItems(Person person, RelativeActions actions) {
        List<MenuItem> items = new ArrayList<>();
        for (FamilyTree.Relation relation : FamilyTree.Relation.values()) {
            if (FamilyTree.canAdd(person, relation)) {
                MenuItem item = new MenuItem(Texts.get("personAdd." + relation.name().toLowerCase(Locale.ROOT)));
                item.setOnAction(e -> actions.add(person, relation));
                items.add(item);
            }
        }
        return items;
    }

    /**
     * {@link #addItems}, then a separator and "Add other person …" (a person without relatives); for {@code null}
     * only the latter.
     */
    static List<MenuItem> addItemsWithOther(Person person, RelativeActions actions) {
        // without a person (empty chronicle) only "Add other person"
        List<MenuItem> items = person == null ? new ArrayList<>() : addItems(person, actions);
        if (!items.isEmpty()) {
            items.add(new SeparatorMenuItem());
        }
        MenuItem other = new MenuItem(Texts.get("personAdd.other"));
        other.setOnAction(e -> actions.addUnrelated());
        items.add(other);
        return items;
    }
}
