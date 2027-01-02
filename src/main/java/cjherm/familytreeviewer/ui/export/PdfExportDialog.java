package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.calendar.CalendarFilter;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ErrorText;
import cjherm.familytreeviewer.ui.common.ProgressDialog;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.person.PersonSearchField;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;

/**
 * "Chronicle → Export as PDF": a person or a calendar as a PDF to print or pass on. The open chronicle stays
 * unchanged.
 */
public final class PdfExportDialog {

    private static final String EXTENSION = ".pdf";
    private static final int FIRST_YEAR = 1800;
    private static final int LAST_YEAR = 2200;

    /** Makes the bytes of the PDF (in the background). */
    private interface Content {
        byte[] create() throws Exception;
    }

    /** What the user chose: the suggested file name (without extension), a description for the log, the content. */
    private record Job(String fileName, String logged, Content content) {
    }

    private PdfExportDialog() {
    }

    /**
     * @param persons       all persons in list order (at least one)
     * @param selected      the person shown in the main window, or {@code null}
     * @param calendarFirst whether the calendar is preselected instead of the person
     * @param filter        what the calendar page shows
     * @param nameDays      whether name days are switched on in the Chronicle Preferences
     * @param lifeText      whether the text about the life is switched on in the settings
     */
    public static void show(Window owner, ChronicleDocument file, List<Person> persons, Person selected,
                            boolean calendarFirst, CalendarFilter filter, boolean nameDays, boolean lifeText) {
        LocalDate today = LocalDate.now();
        ObjectProperty<Person> person = new SimpleObjectProperty<>(selected != null ? selected : persons.get(0));

        RadioButton personChoice = new RadioButton(Texts.get("page.person"));
        RadioButton calendarChoice = new RadioButton(Texts.get("page.calendar"));
        ToggleGroup group = new ToggleGroup();
        group.getToggles().addAll(personChoice, calendarChoice);
        group.selectToggle(calendarFirst ? calendarChoice : personChoice);

        Label personName = new Label();
        personName.setWrapText(true);
        personName.textProperty().bind(person.map(PersonFormat::nameWithLifespan));
        PersonSearchField search = new PersonSearchField(() -> persons, person::set);
        VBox personOptions = options(personChoice, personName, search.withIcon(), hint(Texts.get("pdf.personHint")));

        ComboBox<CalendarPeriod> period = new ComboBox<>();
        period.getItems().setAll(CalendarPeriod.values());
        period.setValue(CalendarPeriod.YEAR);
        period.setConverter(new StringConverter<>() {
            @Override
            public String toString(CalendarPeriod value) {
                return value == null ? "" : value.label();
            }

            @Override
            public CalendarPeriod fromString(String text) {
                return null; // not editable
            }
        });
        // in December the calendar for the next year is wanted
        Spinner<Integer> year = yearSpinner(today.getMonth() == Month.DECEMBER ? today.getYear() + 1 : today.getYear());
        HBox time = new HBox(10, period, year);
        time.setAlignment(Pos.CENTER_LEFT);
        VBox calendarOptions = options(calendarChoice, time, hint(calendarHint(filter, persons)));

        VBox content = new VBox(10, personChoice, personOptions, calendarChoice, calendarOptions);
        content.setPrefWidth(460);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(Texts.get("pdf.title"));
        dialog.setHeaderText(Texts.get("pdf.header"));
        Dialogs.bookHeader(dialog, Help.button("export-pdf"));
        ButtonType export = Dialogs.button(Texts.get("export.button"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(export, Dialogs.cancelButton());
        dialog.getDialogPane().setContent(content);
        if (dialog.showAndWait().orElse(null) != export) {
            return;
        }
        Job job = personChoice.isSelected() ? personJob(file, person.get(), nameDays, lifeText, today)
                : calendarJob(file, persons, filter, period.getValue(), year.getValue());
        save(owner, file, job);
    }

    /** The options below a choice, indented; only usable while it is chosen. */
    private static VBox options(RadioButton choice, Node... nodes) {
        VBox box = new VBox(8, nodes);
        box.setPadding(new Insets(0, 0, 10, 26));
        box.disableProperty().bind(choice.selectedProperty().not());
        return box;
    }

    private static Label hint(String text) {
        Label hint = Styles.hint(text);
        hint.setWrapText(true);
        return hint;
    }

    private static Spinner<Integer> yearSpinner(int start) {
        SpinnerValueFactory.IntegerSpinnerValueFactory years =
                new SpinnerValueFactory.IntegerSpinnerValueFactory(FIRST_YEAR, LAST_YEAR, start);
        years.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer value) {
                return value == null ? "" : value.toString();
            }

            @Override
            public Integer fromString(String text) {
                try {
                    return Math.max(FIRST_YEAR, Math.min(LAST_YEAR, Integer.parseInt(text.trim())));
                } catch (NumberFormatException e) {
                    return years.getValue(); // no number: the year stays
                }
            }
        });
        Spinner<Integer> spinner = new Spinner<>(years);
        spinner.setEditable(true);
        spinner.setPrefWidth(100);
        spinner.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) {
                spinner.commitValue();
                spinner.getEditor().setText(years.getConverter().toString(years.getValue()));
            }
        });
        return spinner;
    }

    /** Says what will be in the calendar: persons and kinds of days as chosen on the calendar page. */
    private static String calendarHint(CalendarFilter filter, List<Person> persons) {
        List<String> parts = new ArrayList<>();
        parts.add(filter.selection() == null ? Texts.get("calendar.allPersons")
                : Texts.get("calendar.somePersons", filter.chosenCount(persons), persons.size()));
        if (filter.birthdays()) {
            parts.add(Texts.get("calendar.birthdays"));
        }
        if (filter.deathDays() && filter.deceased()) {
            parts.add(Texts.get("calendar.deathDays"));
        }
        if (filter.nameDays()) {
            parts.add(Texts.get("calendar.nameDays"));
        }
        if (!filter.deceased()) {
            parts.add(Texts.get("pdf.withoutDeceased"));
        }
        return Texts.get("pdf.calendarHint", String.join(", ", parts));
    }

    private static Job personJob(ChronicleDocument file, Person person, boolean nameDays, boolean lifeText,
                                 LocalDate today) {
        PersonSheet sheet = PersonSheet.of(person, nameDays, lifeText, today);
        Portrait portrait = file.getData().getPortrait(person.getId());
        MediaItem photo = portrait == null ? null : file.getData().getMediaItem(portrait.file());
        Path path = photo == null ? null : file.resolveMedia(photo);
        return new Job(sheet.name(), "person " + person.getId(),
                () -> PersonPdf.create(sheet, path == null ? null
                        : PortraitPicture.load(path, photo.quarterTurns(), portrait), today));
    }

    private static Job calendarJob(ChronicleDocument file, List<Person> persons, CalendarFilter filter,
                                   CalendarPeriod period, int year) {
        List<CalendarPdf.Month> months = period.months(year).stream()
                .map(month -> new CalendarPdf.Month(month, filter.entries(persons, month)))
                .toList();
        String title = Texts.get("pdf.calendarFile", GedcomExportDialog.baseName(file), period.fileLabel(year));
        int entries = months.stream().mapToInt(m -> m.entries().size()).sum();
        return new Job(title, "calendar, " + months.size() + " months, " + entries + " entries",
                () -> CalendarPdf.create(title, months));
    }

    private static void save(Window owner, ChronicleDocument file, Job job) {
        String name = fileName(job.fileName()) + EXTENSION;
        File suggestion = file.getFile() == null ? new File(name) : file.getFile().resolveSibling(name).toFile();
        while (true) {
            File target = ChronicleFileChooser.showPdfDialog(owner, suggestion);
            if (target == null) {
                return;
            }
            long started = System.nanoTime();
            try {
                Integer size = ProgressDialog.run(owner, Texts.get("pdf.title"), Texts.get("pdf.creating"), progress -> {
                    byte[] bytes = job.content().create();
                    if (progress.cancelled()) {
                        return null;
                    }
                    Files.write(target.toPath(), bytes);
                    return bytes.length;
                });
                if (size == null) {
                    Log.info("file", "PDF export cancelled");
                    return;
                }
                Log.info("file", "Exported PDF (" + job.logged() + "): " + size / 1024 + " KB, "
                        + Log.millisSince(started) + " ms");
                done(owner, target);
                return;
            } catch (Exception e) {
                // e.g. the old PDF is still open in another program
                ButtonType otherPlace = Dialogs.button(Texts.get("export.otherPlace"), ButtonBar.ButtonData.OK_DONE);
                if (Dialogs.failure(owner, e, "pdf.title", Texts.get("export.failedHeader", target.getName()),
                        ErrorText.of(e), otherPlace, Dialogs.closeButton()) != otherPlace) {
                    return;
                }
                suggestion = target;
            }
        }
    }

    private static void done(Window owner, File target) {
        ButtonType openFolder = Dialogs.button(Texts.get("export.openFolder"), ButtonBar.ButtonData.LEFT);
        ButtonType openPdf = Dialogs.button(Texts.get("pdf.open"), ButtonBar.ButtonData.OK_DONE);
        ButtonType choice = Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("pdf.title"),
                Texts.get("export.doneHeader"),
                Texts.get("export.doneText", target.getName(), target.getAbsoluteFile().getParent()),
                openFolder, openPdf, Dialogs.closeButton());
        if (choice == openPdf) {
            Browser.openFile(target.toPath());
        } else if (choice == openFolder) {
            Browser.openFile(target.getAbsoluteFile().getParentFile().toPath());
        }
    }

    /** The text without the characters Windows does not allow in file names, e.g. for a name with a "?". */
    static String fileName(String text) {
        String name = text.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ").strip();
        name = name.length() > 100 ? name.substring(0, 100).strip() : name;
        return name.isEmpty() ? "FamilyTreeViewer" : name;
    }
}
