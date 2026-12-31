package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Suggestions for typing places, taken from the places already in the chronicle: those of persons, families and
 * media. Compared without case and accents.
 */
public final class PlaceSuggestions {

    /** A place as the program enters it; parts that are not given are empty. */
    public record Place(String city, String country) {

        /** The first and the last part of a GEDCOM place ("Ulm, Baden-Württemberg, Germany" → Ulm, Germany). */
        public static Place of(String place) {
            List<String> parts = place == null ? List.of()
                    : Arrays.stream(place.split(",")).map(String::trim).filter(p -> !p.isEmpty()).toList();
            return new Place(parts.isEmpty() ? "" : parts.get(0),
                    parts.size() < 2 ? "" : parts.get(parts.size() - 1));
        }

        /** "Ulm, Germany", or only the city. */
        @Override
        public String toString() {
            return country.isEmpty() ? city : city + ", " + country;
        }

        private Place key() {
            return new Place(NameDays.normalize(city), NameDays.normalize(country));
        }
    }

    /** No suggestions. */
    public static final PlaceSuggestions NONE = new PlaceSuggestions(List.of());

    /** Every city once per country, the most frequent first. */
    private final List<Place> cities;
    /** Every country once, the most frequent first. */
    private final List<String> countries;

    PlaceSuggestions(Collection<String> places) {
        Map<Place, Place> spelling = new LinkedHashMap<>();
        Map<Place, Integer> counts = new LinkedHashMap<>();
        Map<String, String> countrySpelling = new LinkedHashMap<>();
        Map<String, Integer> countryCounts = new LinkedHashMap<>();
        for (String text : places) {
            Place place = Place.of(text);
            if (place.city().isEmpty()) {
                continue;
            }
            spelling.putIfAbsent(place.key(), place);
            counts.merge(place.key(), 1, Integer::sum);
            if (!place.country().isEmpty()) {
                countrySpelling.putIfAbsent(place.key().country(), place.country());
                countryCounts.merge(place.key().country(), 1, Integer::sum);
            }
        }
        // "Ulm" alone says less than "Ulm, Germany"; a country entered alone is no city
        cities = counts.keySet().stream()
                .filter(k -> !k.country().isEmpty() || !countryCounts.containsKey(k.city())
                        && counts.keySet().stream().noneMatch(o -> o.city().equals(k.city()) && !o.country().isEmpty()))
                .sorted(Comparator.comparing((Place k) -> -counts.get(k)).thenComparing(Place::city)
                        .thenComparing(Place::country))
                .map(spelling::get)
                .toList();
        countries = countryCounts.keySet().stream()
                .sorted(Comparator.comparing((String k) -> -countryCounts.get(k)).thenComparing(k -> k))
                .map(countrySpelling::get)
                .toList();
    }

    /** All places of the chronicle. */
    public static PlaceSuggestions of(FamilyTree tree) {
        Set<GedcomNode> records = new LinkedHashSet<>();
        for (Person person : tree.getPersons()) {
            records.add(person.getNode());
            person.getSpouseFamilies().forEach(f -> records.add(f.getNode()));
        }
        List<String> places = new ArrayList<>();
        for (GedcomNode record : records) {
            for (GedcomNode event : record.getChildren()) {
                event.children("PLAC").forEach(p -> places.add(p.getValue()));
            }
        }
        tree.getChronicleData().getMediaItems().stream().map(m -> m.details().place())
                .filter(Objects::nonNull).forEach(places::add);
        return new PlaceSuggestions(places);
    }

    /**
     * Cities starting with the typed text, at most {@link NameSuggestions#MAX}; all for an empty text. For a completely typed city only
     * if it is known in several countries: then these.
     */
    public List<Place> cities(String typed) {
        String prefix = NameDays.normalize(typed == null ? "" : typed.trim());
        if (prefix.isEmpty()) {
            return cities;
        }
        List<Place> exact = cities.stream().filter(p -> p.key().city().equals(prefix)).toList();
        if (!exact.isEmpty()) {
            return exact.size() > 1 ? exact : List.of();
        }
        return cities.stream().filter(p -> p.key().city().startsWith(prefix)).limit(NameSuggestions.MAX).toList();
    }

    /** Countries starting with the typed text ({@link NameSuggestions#matching}); all for an empty text. */
    public List<String> countries(String typed) {
        return typed == null || typed.isBlank() ? countries : NameSuggestions.matching(countries, typed);
    }

    /** The country of a city, if the city is known in exactly one. */
    public Optional<String> countryOf(String city) {
        String key = NameDays.normalize(city == null ? "" : city.trim());
        List<String> found = cities.stream().filter(p -> p.key().city().equals(key) && !p.country().isEmpty())
                .map(Place::country).toList();
        return found.size() == 1 ? Optional.of(found.get(0)) : Optional.empty();
    }
}
