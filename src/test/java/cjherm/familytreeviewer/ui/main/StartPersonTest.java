package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.model.FamilyTree;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class StartPersonTest {

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
    }

    @Test
    void lastSelectedPersonComesBack() {
        assertSame(tree.getPerson("@I5@"), StartPerson.choose(tree, "@I5@", n -> {
            throw new AssertionError("no random person needed");
        }));
    }

    @Test
    void unknownOrMissingLastPersonGivesARandomOne() {
        var all = List.copyOf(tree.getPersons());
        assertSame(all.get(3), StartPerson.choose(tree, "@I999@", n -> 3));
        assertSame(all.get(all.size() - 1), StartPerson.choose(tree, null, n -> n - 1));
    }

    @Test
    void mapIsReplacedByThePersonUnlessTheOtherPageShowsIt() {
        assertEquals(Page.TREE, Page.insteadOfMap(Page.PERSON));
        assertEquals(Page.PERSON, Page.insteadOfMap(Page.TREE));
        assertEquals(Page.PERSON, Page.insteadOfMap(Page.CALENDAR));
    }
}
