package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.Person;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TagChoiceTest {

    @Test
    void thePersonTheMediaAreAddedToIsAtTheTop() throws Exception {
        List<Person> all = List.copyOf(TestData.sampleTree().getPersons());
        Person added = all.get(3);
        List<Person> expected = new ArrayList<>(all);
        expected.remove(added);
        expected.add(0, added);
        assertEquals(expected, MediaActions.withFirst(all, added.getId()));
    }

    @Test
    void otherwiseTheOrderStays() throws Exception {
        List<Person> all = List.copyOf(TestData.sampleTree().getPersons());
        assertEquals(all, MediaActions.withFirst(all, null));
        assertEquals(all, MediaActions.withFirst(all, "@unknown@"));
    }
}
