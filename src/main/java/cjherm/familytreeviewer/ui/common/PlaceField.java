package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.texts.Texts;

import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.Arrays;
import java.util.List;

/**
 * Input of a place as city and country; stored as "city, country" without state or the like
 * (user's wish). Existing values such as "Ulm, Baden-Württemberg, Deutschland" are shown as
 * city "Ulm" and country "Deutschland" and are kept unchanged as long as neither field is
 * changed.
 */
public final class PlaceField extends HBox {

    private final TextField city = new TextField();
    private final TextField country = new TextField();
    private final String original;
    private final String originalCity;
    private final String originalCountry;

    /** @param place previous place in GEDCOM format (parts separated by commas), or {@code null} */
    public PlaceField(String place) {
        super(8);
        original = place == null || place.isBlank() ? null : place.trim();
        List<String> parts = original == null ? List.of()
                : Arrays.stream(original.split(",")).map(String::trim).filter(p -> !p.isEmpty()).toList();
        originalCity = parts.isEmpty() ? "" : parts.get(0);
        originalCountry = parts.size() < 2 ? "" : parts.get(parts.size() - 1);
        city.setText(originalCity);
        country.setText(originalCountry);
        city.setPromptText(Texts.get("place.city"));
        country.setPromptText(Texts.get("place.country"));
        city.setPrefColumnCount(10);
        country.setPrefColumnCount(7);
        HBox.setHgrow(city, Priority.ALWAYS);
        HBox.setHgrow(country, Priority.SOMETIMES);
        getChildren().addAll(city, country);
    }

    /** The typed texts, for undo in the edit dialog. */
    public record State(String city, String country) {
    }

    public State state() {
        return new State(city.getText(), country.getText());
    }

    public void restore(State state) {
        city.setText(state.city());
        country.setText(state.country());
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
