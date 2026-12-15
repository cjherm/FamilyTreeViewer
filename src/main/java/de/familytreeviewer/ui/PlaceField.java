package de.familytreeviewer.ui;

import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.util.Arrays;
import java.util.List;

/**
 * Eingabe eines Orts als Stadt und Land; gespeichert wird „Stadt, Land“ ohne Bundesland o. Ä.
 * (Wunsch des Nutzers). Vorhandene Angaben wie „Ulm, Baden-Württemberg, Deutschland“ werden
 * als Stadt „Ulm“ und Land „Deutschland“ gezeigt und bleiben unverändert erhalten, solange
 * keines der beiden Felder geändert wird.
 */
final class PlaceField extends HBox {

    private final TextField city = new TextField();
    private final TextField country = new TextField();
    private final String original;
    private final String originalCity;
    private final String originalCountry;

    /** @param place bisheriger Ort im GEDCOM-Format (Teile durch Kommas getrennt), oder {@code null} */
    PlaceField(String place) {
        super(8);
        original = place == null || place.isBlank() ? null : place.trim();
        List<String> parts = original == null ? List.of()
                : Arrays.stream(original.split(",")).map(String::trim).filter(p -> !p.isEmpty()).toList();
        originalCity = parts.isEmpty() ? "" : parts.get(0);
        originalCountry = parts.size() < 2 ? "" : parts.get(parts.size() - 1);
        city.setText(originalCity);
        country.setText(originalCountry);
        city.setPromptText("Ort");
        country.setPromptText("Land");
        city.setPrefColumnCount(10);
        country.setPrefColumnCount(7);
        HBox.setHgrow(city, Priority.ALWAYS);
        HBox.setHgrow(country, Priority.SOMETIMES);
        getChildren().addAll(city, country);
    }

    /** „Stadt, Land“, nur die Stadt oder nur das Land; unverändert der bisherige Wert; leer {@code null}. */
    String getValue() {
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
