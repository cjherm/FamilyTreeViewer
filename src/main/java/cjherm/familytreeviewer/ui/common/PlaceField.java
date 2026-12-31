package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.model.PlaceSuggestions.Place;
import cjherm.familytreeviewer.texts.Texts;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.function.Function;

/**
 * Input of a place as city and country; stored as "city, country" without state or the like
 * (user's wish). Existing values such as "Ulm, Baden-Württemberg, Deutschland" are shown as
 * city "Ulm" and country "Deutschland" and are kept unchanged as long as neither field is
 * changed.
 * <p>
 * Places already in the chronicle are suggested while typing and with a click into the empty field (user's wish 2026-12-31). Choosing one fills city and
 * country; after typing a city that is known in exactly one country, that country is filled in when the city is left
 * (or Enter is pressed), unless the user typed a country.
 */
public final class PlaceField extends HBox {

    private static final double CITY_LIST_WIDTH = 280;
    private static final double COUNTRY_LIST_WIDTH = 180;

    private final PlaceSuggestions known;
    private final SuggestionField<Place> city;
    private final SuggestionField<String> country;
    private final String original;
    private final String originalCity;
    private final String originalCountry;
    /** The city the country was last looked up for: only a changed city changes the country. */
    private String checkedCity;
    /** Whether the user typed the country; then it is never changed. */
    private boolean countryTyped;
    /** Whether the country was filled in for the city; then it goes when another city is typed. */
    private boolean countryFilled;
    /** Set while the program changes the fields. */
    private boolean filling;

    /**
     * @param place previous place in GEDCOM format (parts separated by commas), or {@code null}
     * @param known the places to suggest
     */
    public PlaceField(String place, PlaceSuggestions known) {
        super(8);
        this.known = known;
        city = new SuggestionField<>(known::cities, Place::toString, Place::city);
        country = new SuggestionField<>(known::countries, Function.identity(), Function.identity());
        original = place == null || place.isBlank() ? null : place.trim();
        Place parts = Place.of(original);
        originalCity = parts.city();
        originalCountry = parts.country();
        checkedCity = originalCity;
        city.setText(originalCity);
        country.setText(originalCountry);
        city.openOnClick(CITY_LIST_WIDTH);
        country.openOnClick(COUNTRY_LIST_WIDTH);
        city.setPromptText(Texts.get("place.city"));
        country.setPromptText(Texts.get("place.country"));
        city.setPrefColumnCount(10);
        country.setPrefColumnCount(7);
        HBox.setHgrow(city, Priority.ALWAYS);
        HBox.setHgrow(country, Priority.SOMETIMES);
        getChildren().addAll(city, country);

        city.chosenProperty().addListener((obs, old, suggestion) -> {
            if (suggestion != null) {
                checkedCity = suggestion.city();
                if (!suggestion.country().isEmpty()) {
                    fillCountry(suggestion.country());
                }
            }
        });
        city.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) {
                completeCountry();
            }
        });
        city.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                completeCountry(); // Enter may press "Apply" without leaving the field
            }
        });
        country.textProperty().addListener((obs, old, text) -> {
            if (!filling) {
                countryTyped = !text.isBlank();
                countryFilled = false;
            }
        });
    }

    /** Fills in the country of a newly typed city, if it is known. */
    private void completeCountry() {
        String typed = city.getText().trim();
        if (typed.equals(checkedCity)) {
            return;
        }
        checkedCity = typed;
        if (countryTyped) {
            return;
        }
        String found = known.countryOf(typed).orElse(null);
        if (found != null) {
            fillCountry(found);
        } else if (countryFilled) {
            fillCountry(""); // it belonged to the city before
        }
    }

    private void fillCountry(String text) {
        filling = true;
        country.restore(text, null);
        filling = false;
        countryTyped = false;
        countryFilled = !text.isEmpty();
    }

    /** Calls {@code action} whenever something is typed. */
    public void onTyped(Runnable action) {
        city.textProperty().addListener((obs, old, text) -> action.run());
        country.textProperty().addListener((obs, old, text) -> action.run());
    }

    /** The typed texts, for undo in the edit dialog. */
    public record State(String city, String country) {
    }

    public State state() {
        return new State(city.getText(), country.getText());
    }

    public void restore(State state) {
        filling = true;
        city.restore(state.city(), null);
        country.restore(state.country(), null);
        filling = false;
        checkedCity = state.city().trim();
        countryTyped = false;
        countryFilled = false;
    }

    /** "City, country", only the city or only the country; the previous value if unchanged; {@code null} if empty. */
    public String getValue() {
        String c = city.getText().trim();
        String l = country.getText().trim();
        if (c.equals(originalCity) && l.equals(originalCountry)) {
            return original;
        }
        if (c.isEmpty()) {
            return l.isEmpty() ? null : l;
        }
        return l.isEmpty() ? c : c + ", " + l;
    }
}
