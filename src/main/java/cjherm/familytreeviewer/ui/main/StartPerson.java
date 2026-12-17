package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;

import java.util.List;
import java.util.function.IntUnaryOperator;

/** Which person a chronicle shows when it is opened. */
final class StartPerson {

    private StartPerson() {
    }

    /**
     * The person last selected in this chronicle if it still exists, otherwise a random one.
     *
     * @param lastId      ID of the person last selected, or {@code null}
     * @param randomIndex gives a random index below the number it gets
     * @return {@code null} only if the chronicle has no persons
     */
    static Person choose(FamilyTree tree, String lastId, IntUnaryOperator randomIndex) {
        Person person = lastId == null ? null : tree.getPerson(lastId);
        if (person != null || tree.getPersons().isEmpty()) {
            return person;
        }
        List<Person> all = List.copyOf(tree.getPersons());
        return all.get(randomIndex.applyAsInt(all.size()));
    }
}
