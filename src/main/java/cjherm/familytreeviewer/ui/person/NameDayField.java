package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.NameDayCalendars;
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
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Input of a name day: by hand ("29.06."), by double-click via a small calendar, or from
 * the list of the chosen name day calendar.
 */
public class NameDayField extends HBox {

    private static final Pattern NUMERIC = Pattern.compile("(\\d{1,2})\\s*\\.\\s*(\\d{1,2})\\.?");
    private static final Pattern NAMED = Pattern.compile("(\\d{1,2})\\.?\\s*([\\p{L}]{3,})\\.?");
    /** Leap year, so that 29 February can be chosen. */
    private static final int LEAP_YEAR = 2024;

    private final TextField text = new TextField();
    private final Supplier<String> givenNames;

    /**
     * @param calendar   the name day calendar chosen in the settings, for "From list …"
     * @param givenNames supplies the currently entered given names (for the search in the list)
     */
    NameDayField(MonthDay initial, NameDays.Calendar calendar, Supplier<String> givenNames) {
        super(6);
        this.givenNames = givenNames;
        setAlignment(Pos.CENTER_LEFT);
        text.setText(initial == null ? "" : shortText(initial));
        text.setPromptText(Texts.get("nameDay.prompt"));
        text.setPrefColumnCount(7);

        text.setTooltip(new Tooltip(Texts.get("nameDay.tooltip")));
        text.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                showCalendar(text);
            }
        });
        Button list = new Button(Texts.get("nameDay.fromList"));
        list.setTooltip(new Tooltip(Texts.get("nameDay.fromListTooltip", NameDayCalendars.title(calendar))));
        list.setOnAction(e -> new NameDayListDialog(getScene().getWindow(), calendar, firstGivenName())
                .showAndWait().ifPresent(this::setValue));
        getChildren().addAll(text, list);
    }

    /** {@code true} if the field is empty or contains a valid day. */
    boolean isValid() {
        return text.getText().isBlank() || parse(text.getText()) != null;
    }

    /** The entered day, or {@code null} (empty or invalid, see {@link #isValid()}). */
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

    // --- Texts -------------------------------------------------------------------------

    /** "29.06." */
    static String shortText(MonthDay day) {
        return String.format("%02d.%02d.", day.getDayOfMonth(), day.getMonthValue());
    }

    /** Day and month name, e.g. "29 June" (German "29. Juni", Polish "29 czerwca"). */
    public static String longText(MonthDay day) {
        return Texts.get("nameDay.long", day.getDayOfMonth(), GedcomDateFormatter.monthNameAfterDay(day.getMonthValue()));
    }

    /** Reads "29.06.", "29.6", "29. Juni" or "29 Jun"; {@code null} if it is not a valid day. */
    static MonthDay parse(String input) {
        String s = input == null ? "" : input.trim();
        try {
            Matcher m = NUMERIC.matcher(s);
            if (m.matches()) {
                return MonthDay.of(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            }
            m = NAMED.matcher(s);
            if (m.matches()) {
                String name = m.group(2).toLowerCase(Texts.locale());
                for (Month month : Month.values()) {
                    String full = month.getDisplayName(TextStyle.FULL, Texts.locale()).toLowerCase(Texts.locale());
                    if (full.startsWith(name)) {
                        return MonthDay.of(month, Integer.parseInt(m.group(1)));
                    }
                }
            }
        } catch (java.time.DateTimeException e) {
            return null; // e.g. 31.02.
        }
        return null;
    }

    // --- Small calendar ------------------------------------------------------------------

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
            title.setText(m.getDisplayName(TextStyle.FULL_STANDALONE, Texts.locale()));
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

    /** Cell for list entries "Piotr – 29. Juni". */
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
