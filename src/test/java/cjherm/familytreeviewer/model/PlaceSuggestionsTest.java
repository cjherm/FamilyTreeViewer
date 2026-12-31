package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.PlaceSuggestions.Place;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Suggestions for the place fields, and the country that belongs to a city. */
class PlaceSuggestionsTest {

    private final PlaceSuggestions places = new PlaceSuggestions(List.of("Ulm, Baden-Württemberg, Germany", "Ulm",
            "ulm, germany", "Neustadt, Germany", "Neustadt, Poland", "Uelzen", "Łódź, Poland", "Germany", " , "));

    @Test
    void citiesWithTheirCountryMostFrequentFirst() {
        assertEquals(List.of(new Place("Ulm", "Germany"), new Place("Uelzen", "")), places.cities("u"));
        assertEquals(List.of(new Place("Łódź", "Poland")), places.cities("LOD"));
        assertEquals(List.of("Ulm, Germany", "Łódź, Poland", "Neustadt, Germany", "Neustadt, Poland", "Uelzen"),
                places.cities(" ").stream().map(Place::toString).toList(), "all for an empty field");
        assertEquals(List.of("Germany", "Poland"), places.countries(""));
        assertEquals(List.of(), places.cities("ger"), "a country alone is no city");
    }

    @Test
    void completeCityOnlyOffersACountryToChoose() {
        assertEquals(List.of(), places.cities("ulm"));
        assertEquals(List.of(new Place("Neustadt", "Germany"), new Place("Neustadt", "Poland")),
                places.cities("Neustadt"));
    }

    @Test
    void countryOnlyWhenItIsCertain() {
        assertEquals(Optional.of("Germany"), places.countryOf(" ULM "));
        assertEquals(Optional.empty(), places.countryOf("Neustadt"));
        assertEquals(Optional.empty(), places.countryOf("Uelzen"));
        assertEquals(Optional.empty(), places.countryOf(""));
        assertEquals(List.of("Germany"), places.countries("g"));
    }

    @Test
    void placesOfPersonsFamiliesAndMedia() {
        FamilyTree tree = TestData.sampleTree();
        tree.editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(new MediaItem("a.jpg", null, List.of())
                .withDetails(new MediaDetails(null, "Xanten, Germany", null))));
        PlaceSuggestions all = PlaceSuggestions.of(tree);
        assertEquals(List.of(new Place("Xanten", "Germany")), all.cities("xan"));
        String birthPlace = tree.getPersons().stream().map(p -> PersonData.of(p).birthPlace())
                .filter(java.util.Objects::nonNull).findFirst().orElseThrow();
        String city = Place.of(birthPlace).city();
        assertEquals(city, all.cities(city.substring(0, city.length() - 1)).get(0).city());
    }
}
