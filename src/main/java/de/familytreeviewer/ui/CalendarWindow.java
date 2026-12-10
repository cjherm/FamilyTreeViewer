package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.Anniversary;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Kalender mit Geburts- und Todestagen (nur taggenau bekannte Daten), Monat für Monat.
 * Bleibt neben dem Hauptfenster offen; ein Klick auf einen Eintrag zeigt die Person dort an.
 */
class CalendarWindow {

    private static final List<String> WEEKDAYS = List.of("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So");
    private static final double PORTRAIT_HEIGHT = 30;

    private final Stage stage = new Stage();
    private final Supplier<List<Person>> persons;
    private final ImageActions images;
    private final Consumer<Person> jumpTo;

    private final Label monthLabel = Styles.style(new Label(), "calendar-month");
    private final Label countLabel = Styles.label("", Styles.SECONDARY);
    private final Label selectionLabel = Styles.label("", Styles.SECONDARY);
    private final CheckBox birthdays = new CheckBox("Geburtstage");
    private final CheckBox deathDays = new CheckBox("Todestage");
    private final CheckBox deceased = new CheckBox("Verstorbene");
    private final CheckBox nameDays = new CheckBox("Namenstage");
    private final GridPane grid = new GridPane();

    private YearMonth month = YearMonth.now();
    /** IDs der ausgewählten Personen, {@code null} = alle. */
    private Set<String> selection;

    /**
     * @param persons alle Personen, sortiert wie in der Personenliste
     * @param jumpTo  zeigt eine Person im Hauptfenster an
     */
    CalendarWindow(Window owner, Supplier<List<Person>> persons, ImageActions images, Consumer<Person> jumpTo) {
        this.persons = persons;
        this.images = images;
        this.jumpTo = jumpTo;

        stage.initOwner(owner);
        stage.setTitle("Kalender");

        Button previous = new Button("‹");
        previous.setTooltip(new Tooltip("Vorheriger Monat (Bild ↑)"));
        previous.setOnAction(e -> showMonth(month.minusMonths(1)));
        Button next = new Button("›");
        next.setTooltip(new Tooltip("Nächster Monat (Bild ↓)"));
        next.setOnAction(e -> showMonth(month.plusMonths(1)));
        Button today = new Button("Heute");
        today.setOnAction(e -> showMonth(YearMonth.now()));
        monthLabel.setMinWidth(150);
        monthLabel.setAlignment(Pos.CENTER);

        for (CheckBox box : List.of(birthdays, deathDays, nameDays, deceased)) {
            box.setSelected(true);
            box.setOnAction(e -> render());
        }
        deathDays.disableProperty().bind(deceased.selectedProperty().not());
        Button choose = new Button("Personen auswählen …");
        choose.setOnAction(e -> choosePersons());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(8, previous, monthLabel, next, today, countLabel, spacer,
                birthdays, deathDays, nameDays, deceased, choose, selectionLabel);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(10));

        for (int i = 0; i < 7; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / 7);
            grid.getColumnConstraints().add(column);
        }
        Styles.style(grid, "calendar-grid");
        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setPadding(new Insets(0, 10, 10, 10));

        Button close = new Button("Schließen");
        close.setCancelButton(true);
        close.setOnAction(e -> stage.close());
        HBox bottom = new HBox(close);
        bottom.setAlignment(Pos.CENTER_RIGHT);
        bottom.setPadding(new Insets(0, 10, 10, 10));

        BorderPane root = new BorderPane(scroll, top, null, bottom, null);
        Scene scene = new Scene(root, 1150, 780);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.PAGE_UP) {
                showMonth(month.minusMonths(1));
            } else if (e.getCode() == KeyCode.PAGE_DOWN) {
                showMonth(month.plusMonths(1));
            }
        });
        stage.setScene(scene);
        render();
    }

    void show() {
        stage.show();
        stage.toFront();
    }

    boolean isShowing() {
        return stage.isShowing();
    }

    /** Neu aufbauen, z. B. nachdem Personen oder Porträts geändert wurden. */
    void refresh() {
        render();
    }

    private void showMonth(YearMonth month) {
        this.month = month;
        render();
    }

    private void choosePersons() {
        new PersonSelectionDialog(stage, persons.get(), selection).showAndWait().ifPresent(chosen -> {
            selection = chosen.ids();
            render();
        });
    }

    private void render() {
        String name = month.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, Locale.GERMANY);
        monthLabel.setText(name + " " + month.getYear());

        List<Person> all = persons.get();
        List<Person> shown = all.stream()
                .filter(p -> selection == null || selection.contains(p.getId()))
                .filter(p -> deceased.isSelected() || !p.isDeceased())
                .toList();
        selectionLabel.setText(selection == null ? "Alle Personen"
                : all.stream().filter(p -> selection.contains(p.getId())).count() + " von " + all.size() + " Personen");
        boolean nameDaysEnabled = AppSettings.isNameDaysEnabled();
        nameDays.setVisible(nameDaysEnabled);
        nameDays.setManaged(nameDaysEnabled);
        List<Anniversary> entries = Anniversary.inMonth(shown, month, nameDaysEnabled && nameDays.isSelected())
                .stream()
                .filter(a -> switch (a.type()) {
                    case BIRTH -> birthdays.isSelected();
                    case DEATH -> deathDays.isSelected();
                    case NAME_DAY -> true;
                })
                .toList();
        countLabel.setText(entries.isEmpty() ? "keine Einträge" : Styles.count(entries.size(), "Eintrag", "Einträge"));

        grid.getChildren().clear();
        for (int i = 0; i < 7; i++) {
            grid.add(Styles.style(new Label(WEEKDAYS.get(i)), "calendar-weekday"), i, 0);
        }
        LocalDate first = month.atDay(1);
        int offset = first.getDayOfWeek().getValue() - 1;
        int cells = (int) Math.ceil((offset + month.lengthOfMonth()) / 7.0) * 7;
        LocalDate today = LocalDate.now();
        for (int cell = 0; cell < cells; cell++) {
            int day = cell - offset + 1;
            VBox box = new VBox(3);
            Styles.style(box, "calendar-day");
            box.setMinHeight(110);
            if (day < 1 || day > month.lengthOfMonth()) {
                Styles.style(box, "empty");
            } else {
                LocalDate date = month.atDay(day);
                if (date.equals(today)) {
                    Styles.style(box, "today");
                }
                box.getChildren().add(Styles.style(new Label(String.valueOf(day)), "calendar-day-number"));
                entries.stream().filter(a -> a.date().equals(date)).forEach(a -> box.getChildren().add(entry(a)));
            }
            grid.add(box, cell % 7, cell / 7 + 1);
        }
    }

    private Node entry(Anniversary a) {
        Person person = a.person();
        Label text = new Label(PersonFormat.anniversary(a));
        text.setWrapText(true);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox entry = new HBox(5, images.plainPortrait(person, PORTRAIT_HEIGHT), text);
        entry.setAlignment(Pos.CENTER_LEFT);
        Styles.style(entry, "calendar-entry");
        if (person.isDeceased()) {
            Styles.style(entry, "deceased");
        }
        String detail = switch (a.type()) {
            case BIRTH -> "Geboren am " + GedcomDateFormatter.format(person.getBirth().date());
            case DEATH -> "Gestorben am " + GedcomDateFormatter.format(person.getDeath().date());
            case NAME_DAY -> "Namenstag am " + NameDayField.longText(person.getNameDay());
        };
        Tooltip.install(entry, new Tooltip(person.getFullName() + "\n" + detail
                + "\nKlicken, um die Person anzuzeigen"));
        entry.setOnMouseClicked(e -> jumpTo.accept(person));
        return entry;
    }
}
