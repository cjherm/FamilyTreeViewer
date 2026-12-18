package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Surname suggestions in the edit dialog. */
class NameSuggestionsTest {

    private final List<String> surnames = NameSuggestions.surnames(TestData.sampleTree().getPersons());

    @Test
    void surnamesAreUniqueMostFrequentFirst() {
        // Müller 6×, Schäfer 2×, the others once (alphabetically)
        assertEquals(List.of("Müller", "Schäfer", "Becker", "Schmidt", "Weber"), surnames);
    }

    @Test
    void matchingIgnoresCaseAndAccents() {
        assertEquals(List.of("Schäfer", "Schmidt"), NameSuggestions.matching(surnames, "sch"));
        assertEquals(List.of("Müller"), NameSuggestions.matching(surnames, "mu"));
        assertEquals(List.of("Schäfer"), NameSuggestions.matching(surnames, "SCHA"));
    }

    @Test
    void nothingToSuggest() {
        assertEquals(List.of(), NameSuggestions.matching(surnames, ""));
        assertEquals(List.of(), NameSuggestions.matching(surnames, "  "));
        assertEquals(List.of(), NameSuggestions.matching(surnames, "Xaver"));
        // already complete: no list that would cover the next field
        assertEquals(List.of(), NameSuggestions.matching(surnames, "müller"));
    }

    @Test
    void birthSurnamesCountToo() {
        FamilyTree tree = TestData.sampleTree();
        Person anna = tree.getPersons().stream().filter(p -> p.getGivenName().equals("Anna")).findFirst().orElseThrow();
        PersonData d = PersonData.of(anna);
        tree.updatePerson(anna, new PersonData(d.givenName(), "Müller", d.sex(), d.birthDate(), d.birthPlace(),
                d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), d.noChildren(),
                d.noSiblings(), d.nameDay(), "Schmidt", d.baptism(), d.firstCommunion(), d.confirmation(),
                d.partnerships(), d.education(), d.occupations()));
        List<String> names = NameSuggestions.surnames(tree.getPersons());
        assertEquals("Müller", names.get(0));
        // Anna is now "Müller, born Schmidt": Schmidt is still suggested
        assertEquals(List.of("Schmidt"), NameSuggestions.matching(names, "schm"));
    }
}
