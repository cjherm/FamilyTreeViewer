package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.NameDays;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.time.Month;
import java.time.MonthDay;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Eingabe eines Namenstags: von Hand („29.06.“), per Doppelklick über einen kleinen Kalender oder
 * aus der Liste des eingestellten Namenstagskalenders.
 */
class NameDayField extends HBox {

    private static final Pattern NUMERIC = Pattern.compile("(\\d{1,2})\\s*\\.\\s*(\\d{1,2})\\.?");
    private static final Pattern NAMED = Pattern.compile("(\\d{1,2})\\.?\\s*([\\p{L}]{3,})\\.?");
    /** Schaltjahr, damit der 29. Februar wählbar ist. */
    private static final int LEAP_YEAR = 2024;

    private final TextField text = new TextField();
    private final Supplier<String> givenNames;

    /**
     * @param givenNames liefert die aktuell eingetragenen Vornamen (für die Suche in der Liste)
     */
    NameDayField(MonthDay initial, Supplier<String> givenNames) {
        super(6);
        this.givenNames = givenNames;
        setAlignment(Pos.CENTER_LEFT);
        text.setText(initial == null ? "" : shortText(initial));
        text.setPromptText("TT.MM.");
        text.setPrefColumnCount(7);

        text.setTooltip(new Tooltip("Tag und Monat, z. B. 29.06.\nDoppelklick öffnet einen Kalender."));
        text.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                showCalendar(text);
            }
        });
        NameDays.Calendar calendar = AppSettings.getNameDayCalendar();
        Button list = new Button("Aus Liste …");
        list.setTooltip(new Tooltip("Aus dem Namenstagskalender wählen (" + calendar.title() + ")"));
        list.setOnAction(e -> new NameDayListDialog(getScene().getWindow(), calendar, firstGivenName())
                .showAndWait().ifPresent(this::setValue));
        getChildren().addAll(text, list);
    }

    /** {@code true}, wenn das Feld leer ist oder einen gültigen Tag enthält. */
    boolean isValid() {
        return text.getText().isBlank() || parse(text.getText()) != null;
    }

    /** Der eingegebene Tag, oder {@code null} (leer oder ungültig, siehe {@link #isValid()}). */
    MonthDay getValue() {
        return parse(text.getText());
    }

    void setValue(MonthDay day) {
        text.setText(day == null ? "" : shortText(day));
    }

    TextField textField() {
        return text;
    }

    private String firstGivenName() {
        String names = givenNames.get();
        return names == null || names.isBlank() ? "" : names.trim().split("\\s+")[0];
    }

    // --- Texte -------------------------------------------------------------------------

    /** „29.06.“ */
    static String shortText(MonthDay day) {
        return String.format("%02d.%02d.", day.getDayOfMonth(), day.getMonthValue());
    }

    /** „29. Juni“ */
    static String longText(MonthDay day) {
        return day.getDayOfMonth() + ". " + day.getMonth().getDisplayName(TextStyle.FULL, Locale.GERMANY);
    }

    /** Liest „29.06.“, „29.6“, „29. Juni“ oder „29 Jun“; {@code null}, wenn kein gültiger Tag. */
    static MonthDay parse(String input) {
        String s = input == null ? "" : input.trim();
        try {
            Matcher m = NUMERIC.matcher(s);
            if (m.matches()) {
                return MonthDay.of(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            }
            m = NAMED.matcher(s);
            if (m.matches()) {
                String name = m.group(2).toLowerCase(Locale.GERMANY);
                for (Month month : Month.values()) {
                    String full = month.getDisplayName(TextStyle.FULL, Locale.GERMANY).toLowerCase(Locale.GERMANY);
                    if (full.startsWith(name)) {
                        return MonthDay.of(month, Integer.parseInt(m.group(1)));
                    }
                }
            }
        } catch (java.time.DateTimeException e) {
            return null; // z. B. 31.02.
        }
        return null;
    }

    // --- Kleiner Kalender ------------------------------------------------------------------

    private void showCalendar(Node anchor) {
        MonthDay current = getValue();
        Popup popup = new Popup();
        popup.setAutoHide(true);
        int[] month = {current == null ? java.time.LocalDate.now().getMonthValue() : current.getMonthValue()};

        Label title = Styles.bold("");
        title.setMinWidth(110);
        title.setAlignment(Pos.CENTER);
        GridPane days = new GridPane();
        days.setHgap(2);
        days.setVgap(2);
        Runnable[] render = new Runnable[1];
        Button previous = new Button("‹");
        previous.setOnAction(e -> {
            month[0] = month[0] == 1 ? 12 : month[0] - 1;
            render[0].run();
        });
        Button next = new Button("›");
        next.setOnAction(e -> {
            month[0] = month[0] == 12 ? 1 : month[0] + 1;
            render[0].run();
        });
        render[0] = () -> {
            Month m = Month.of(month[0]);
            title.setText(m.getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMANY));
            days.getChildren().clear();
            for (int d = 1; d <= m.length(true); d++) {
                MonthDay day = MonthDay.of(m, d);
                Button button = new Button(String.valueOf(d));
                button.setMinWidth(34);
                button.setFocusTraversable(false);
                if (day.equals(current)) {
                    button.setDefaultButton(true);
                }
                button.setOnAction(e -> {
                    setValue(day);
                    popup.hide();
                });
                days.add(button, (d - 1) % 7, (d - 1) / 7);
            }
        };
        render[0].run();

        HBox header = new HBox(6, previous, title, next);
        header.setAlignment(Pos.CENTER);
        VBox box = new VBox(8, header, days);
        box.setPadding(new Insets(10));
        Styles.style(box, "name-day-popup");
        popup.getContent().add(box);
        box.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                popup.hide();
            }
        });
        var bounds = anchor.localToScreen(anchor.getBoundsInLocal());
        popup.show(anchor, bounds.getMinX(), bounds.getMaxY() + 2);
    }

    /** Zelle für Listeneinträge „Piotr – 29. Juni“. */
    static ListCell<NameDays.Entry> entryCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(NameDays.Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                setText(empty || entry == null ? null : entry.name() + " – " + longText(entry.day()));
            }
        };
    }
}
