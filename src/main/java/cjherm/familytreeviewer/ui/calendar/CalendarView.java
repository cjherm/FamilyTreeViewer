package cjherm.familytreeviewer.ui.calendar;

import cjherm.familytreeviewer.app.AppSettings;
import cjherm.familytreeviewer.model.Anniversary;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.NameDayField;
import cjherm.familytreeviewer.ui.person.PersonSelectionDialog;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Calendar with birthdays and death days (only dates known to the day), month by month.
 * Right page of the main window (bookmark "Calendar"); clicking an entry shows the person.
 */
public class CalendarView extends BorderPane {

    private static final List<String> WEEKDAYS = List.of(Texts.get("calendar.weekdays").split(","));
    private static final double PORTRAIT_HEIGHT = 30;

    private final Supplier<List<Person>> persons;
    private final MediaActions images;
    private final Consumer<Person> jumpTo;

    private final Label monthLabel = Styles.style(new Label(), "calendar-month");
    private final Label countLabel = Styles.label("", Styles.SECONDARY);
    private final Label selectionLabel = Styles.label("", Styles.SECONDARY);
    private final CheckBox birthdays = new CheckBox(Texts.get("calendar.birthdays"));
    private final CheckBox deathDays = new CheckBox(Texts.get("calendar.deathDays"));
    private final CheckBox deceased = new CheckBox(Texts.get("calendar.deceased"));
    private final CheckBox nameDays = new CheckBox(Texts.get("calendar.nameDays"));
    private final GridPane grid = new GridPane();

    private YearMonth month = YearMonth.now();
    /** IDs of the selected persons, {@code null} = all. */
    private Set<String> selection;

    /**
     * @param persons all persons, sorted as in the person list
     * @param jumpTo  shows a person in the main window
     */
    public CalendarView(Supplier<List<Person>> persons, MediaActions images, Consumer<Person> jumpTo) {
        this.persons = persons;
        this.images = images;
        this.jumpTo = jumpTo;

        Button previous = new Button("‹");
        previous.setTooltip(new Tooltip(Texts.get("calendar.previous")));
        previous.setOnAction(e -> showMonth(month.minusMonths(1)));
        Button next = new Button("›");
        next.setTooltip(new Tooltip(Texts.get("calendar.next")));
        next.setOnAction(e -> showMonth(month.plusMonths(1)));
        Button today = new Button(Texts.get("calendar.today"));
        today.setOnAction(e -> showMonth(YearMonth.now()));
        monthLabel.setMinWidth(150);
        monthLabel.setAlignment(Pos.CENTER);

        for (CheckBox box : List.of(birthdays, deathDays, nameDays, deceased)) {
            box.setSelected(true);
            box.setOnAction(e -> render());
        }
        deathDays.disableProperty().bind(deceased.selectedProperty().not());
        Button choose = new Button(Texts.get("calendar.choosePersons"));
        choose.setOnAction(e -> choosePersons());

        // two rows so it fits on the book page: month, the filters below it
        HBox monthRow = new HBox(8, previous, monthLabel, next, today, countLabel);
        monthRow.setAlignment(Pos.CENTER_LEFT);
        FlowPane filters = new FlowPane(12, 6, birthdays, deathDays, nameDays, deceased, choose, selectionLabel);
        filters.setAlignment(Pos.CENTER_LEFT);
        VBox top = new VBox(8, monthRow, filters);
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

        setTop(top);
        setCenter(scroll);
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.PAGE_UP) {
                showMonth(month.minusMonths(1));
            } else if (e.getCode() == KeyCode.PAGE_DOWN) {
                showMonth(month.plusMonths(1));
            }
        });
        render();
    }

    /** Rebuilds, e.g. after persons or portraits were changed. */
    public void refresh() {
        render();
    }

    private void showMonth(YearMonth month) {
        this.month = month;
        render();
    }

    private void choosePersons() {
        new PersonSelectionDialog(getScene().getWindow(), persons.get(), selection).showAndWait().ifPresent(chosen -> {
            selection = chosen.ids();
            render();
        });
    }

    private void render() {
        monthLabel.setText(Texts.get("date.monthYear", GedcomDateFormatter.monthName(month.getMonthValue()),
                month.getYear()));

        List<Person> all = persons.get();
        List<Person> shown = all.stream()
                .filter(p -> selection == null || selection.contains(p.getId()))
                .filter(p -> deceased.isSelected() || !p.isDeceased())
                .toList();
        selectionLabel.setText(selection == null ? Texts.get("calendar.allPersons")
                : Texts.get("calendar.somePersons", all.stream().filter(p -> selection.contains(p.getId())).count(),
                        all.size()));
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
        countLabel.setText(entries.isEmpty() ? Texts.get("calendar.noEntries") : Texts.count("count.entries", entries.size()));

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
            case BIRTH -> Texts.get("calendar.bornOn", GedcomDateFormatter.format(person.getBirth().date()));
            case DEATH -> Texts.get("calendar.diedOn", GedcomDateFormatter.format(person.getDeath().date()));
            case NAME_DAY -> Texts.get("calendar.nameDayOn", NameDayField.longText(person.getNameDay()));
        };
        Tooltip.install(entry, new Tooltip(Texts.get("calendar.entryTooltip", PersonFormat.fullName(person), detail)));
        entry.setOnMouseClicked(e -> jumpTo.accept(person));
        return entry;
    }
}
