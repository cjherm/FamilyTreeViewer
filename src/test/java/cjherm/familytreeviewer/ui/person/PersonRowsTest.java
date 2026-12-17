package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.MonthDay;
import java.util.List;

import static cjherm.familytreeviewer.ui.person.PersonRows.DataRow.BIRTH;
import static cjherm.familytreeviewer.ui.person.PersonRows.DataRow.DEATH;
import static cjherm.familytreeviewer.ui.person.PersonRows.DataRow.NAME_DAY;
import static cjherm.familytreeviewer.ui.person.PersonRows.DataRow.SEX;
import static cjherm.familytreeviewer.ui.person.PersonRows.FamilyRow.CHILDREN;
import static cjherm.familytreeviewer.ui.person.PersonRows.FamilyRow.MARRIAGE;
import static cjherm.familytreeviewer.ui.person.PersonRows.FamilyRow.PARTNER;
import static cjherm.familytreeviewer.ui.person.PersonRows.Section.NOTES;
import static cjherm.familytreeviewer.ui.person.PersonRows.Section.OCCUPATION;
import static cjherm.familytreeviewer.ui.person.PersonRows.Section.PARENTS;
import static cjherm.familytreeviewer.ui.person.PersonRows.Section.PARTNERS_AND_CHILDREN;
import static cjherm.familytreeviewer.ui.person.PersonRows.Section.PERSONAL_DATA;
import static cjherm.familytreeviewer.ui.person.PersonRows.Section.SIBLINGS;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PersonRowsTest {

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
    }

    @Test
    void karlShowsHisFamilyButNoEmptySections() {
        Person karl = tree.getPerson("@I3@");
        assertEquals(List.of(PERSONAL_DATA, OCCUPATION, PARENTS, SIBLINGS, PARTNERS_AND_CHILDREN),
                PersonRows.sections(karl, true));
        assertEquals(List.of(SEX, BIRTH), PersonRows.dataRows(karl, true));
        assertEquals(List.of(PARTNER, MARRIAGE, CHILDREN),
                PersonRows.familyRows(karl, karl.getSpouseFamilies().get(0)));
    }

    @Test
    void deceasedGrandfatherWithNotesButWithoutParentsAndSiblings() {
        Person grandfather = tree.getPerson("@I1@");
        assertEquals(List.of(PERSONAL_DATA, OCCUPATION, PARTNERS_AND_CHILDREN, NOTES),
                PersonRows.sections(grandfather, true));
        assertEquals(List.of(SEX, BIRTH, DEATH), PersonRows.dataRows(grandfather, true));
    }

    @Test
    void onlyTheFlagsShowEmptyFamilySections() {
        Person lena = tree.getPerson("@I11@");
        assertEquals(List.of(PERSONAL_DATA, PARENTS), PersonRows.sections(lena, true));

        tree.updatePerson(lena, PersonData.of(lena).withNoChildren(true).withNoSiblings(true));
        assertEquals(List.of(PERSONAL_DATA, PARENTS, SIBLINGS, PARTNERS_AND_CHILDREN),
                PersonRows.sections(lena, true));
    }

    @Test
    void nameDayOnlyWhenSwitchedOn() {
        Person karl = tree.getPerson("@I3@");
        tree.updatePerson(karl, PersonData.of(karl).withNameDay(MonthDay.of(11, 4)));
        assertEquals(List.of(SEX, BIRTH, NAME_DAY), PersonRows.dataRows(karl, true));
        assertEquals(List.of(SEX, BIRTH), PersonRows.dataRows(karl, false));
    }
}
