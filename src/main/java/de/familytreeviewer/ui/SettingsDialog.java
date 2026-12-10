package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.FileAssociation;
import de.familytreeviewer.model.NameDays;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Window;

import java.io.IOException;

/**
 * Einstellungen der Anwendung, nach Bereichen gruppiert. Neue Einstellungen werden als
 * weitere Zeile im passenden Bereich (oder als neuer Bereich) ergänzt.
 * <p>
 * Liefert {@code true}, wenn mit OK bestätigt und gespeichert wurde.
 */
public class SettingsDialog extends Dialog<Boolean> {

    private final CheckBox openLastFile = new CheckBox(StartWindow.AUTO_OPEN_TEXT);
    private final Spinner<Integer> maxUndoSteps = new Spinner<>();
    private final ComboBox<Theme> theme = new ComboBox<>();
    private final ComboBox<MapService> mapService = new ComboBox<>();
    private final CheckBox nameDays = new CheckBox("Namenstage verwenden");
    private final ComboBox<NameDays.Calendar> nameDayCalendar = new ComboBox<>();
    private final CheckBox fileAssociation = new CheckBox("„.chronik“-Dateien mit FamilyTreeViewer verknüpfen");

    private final GridPane grid = new GridPane();
    private int row;

    /**
     * @param nameDaysInFile Anzahl der Personen mit Namenstag in der geöffneten Chronik; beim
     *                       Deaktivieren der Namenstage wird gewarnt, dass sie gelöscht werden
     */
    public SettingsDialog(Window owner, long nameDaysInFile) {
        initOwner(owner);
        setTitle("Einstellungen");
        setHeaderText(null);

        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        openLastFile.setSelected(AppSettings.isOpenLastFileOnStartup());
        maxUndoSteps.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(
                AppSettings.MIN_UNDO_STEPS_SETTING, AppSettings.MAX_UNDO_STEPS_SETTING,
                AppSettings.getMaxUndoSteps()));
        maxUndoSteps.setEditable(true);
        maxUndoSteps.setPrefWidth(100);
        theme.getItems().setAll(Theme.values());
        theme.setValue(AppSettings.getTheme());
        mapService.getItems().setAll(MapService.values());
        mapService.setValue(AppSettings.getMapService());
        nameDays.setSelected(AppSettings.isNameDaysEnabled());
        nameDayCalendar.getItems().setAll(NameDays.Calendar.values());
        nameDayCalendar.setValue(AppSettings.getNameDayCalendar());
        nameDayCalendar.disableProperty().bind(nameDays.selectedProperty().not());
        Button addCalendar = new Button("Hinzufügen");
        addCalendar.setDisable(true); // eigene Kalender hinzufügen: noch nicht umgesetzt

        section("Allgemein");
        grid.add(openLastFile, 0, row++, 2, 1);
        grid.add(Styles.hint("Ist der Haken gesetzt, wird das Hauptmenü beim Start übersprungen.\n"
                + "Haken entfernen, um es wieder anzuzeigen."), 0, row++, 2, 1);

        section("Darstellung");
        grid.add(new Label("Farbschema:"), 0, row);
        grid.add(theme, 1, row++);

        section("Orte");
        grid.add(new Label("Kartendienst:"), 0, row);
        grid.add(mapService, 1, row++);
        grid.add(Styles.hint("Ein Klick auf einen Ort öffnet ihn in diesem Dienst im Browser."), 0, row++, 2, 1);

        section("Namenstage");
        grid.add(nameDays, 0, row++, 2, 1);
        grid.add(new Label("Namenstagskalender:"), 0, row);
        grid.add(new HBox(8, nameDayCalendar, addCalendar), 1, row++);
        grid.add(Styles.hint("Namenstage werden pro Person in „Person bearbeiten“ eingetragen und\n"
                + "erscheinen in der Personenansicht und im Kalender."), 0, row++, 2, 1);

        section("Windows");
        boolean available = FileAssociation.isAvailable();
        fileAssociation.setSelected(AppSettings.isFileAssociationEnabled());
        fileAssociation.setDisable(!available);
        grid.add(fileAssociation, 0, row++, 2, 1);
        grid.add(Styles.hint(available
                ? "Chroniken bekommen im Explorer ein eigenes Symbol, ein Doppelklick öffnet sie.\n"
                        + "Haken entfernen, um die Verknüpfung aus Windows wieder zu entfernen."
                : "Nur verfügbar, wenn FamilyTreeViewer als Programm (FamilyTreeViewer.exe) läuft."),
                0, row++, 2, 1);

        section("Bearbeiten");
        grid.add(new Label("Maximale „Rückgängig“-Schritte:"), 0, row);
        grid.add(maxUndoSteps, 1, row++);

        getDialogPane().setContent(grid);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, e -> {
            boolean disabling = AppSettings.isNameDaysEnabled() && !nameDays.isSelected();
            if (disabling && nameDaysInFile > 0 && !confirmRemoveNameDays(nameDaysInFile)) {
                e.consume(); // Dialog bleibt offen
            }
        });
        setResultConverter(button -> {
            if (button != ButtonType.OK) {
                return false;
            }
            save();
            return true;
        });
    }

    private boolean confirmRemoveNameDays(long count) {
        ButtonType remove = Dialogs.button("Deaktivieren und löschen", ButtonBar.ButtonData.OK_DONE);
        String persons = count == 1 ? "einer Person" : count + " Personen";
        return Dialogs.ask(getDialogPane().getScene().getWindow(), Alert.AlertType.WARNING,
                "Namenstage deaktivieren", "Namenstage deaktivieren?",
                "Dadurch werden alle Namenstage in der geöffneten Chronik gelöscht (bei " + persons + ").\n"
                        + "Mit „Rückgängig“ lassen sie sich wiederherstellen.",
                remove, Dialogs.cancelButton()) == remove;
    }

    private void section(String title) {
        if (row > 0) {
            grid.add(new Separator(), 0, row++, 2, 1);
        }
        grid.add(Styles.bold(title), 0, row++, 2, 1);
    }

    private void save() {
        AppSettings.setOpenLastFileOnStartup(openLastFile.isSelected());
        AppSettings.setMaxUndoSteps(undoStepsInput());
        AppSettings.setTheme(theme.getValue());
        AppSettings.setMapService(mapService.getValue());
        AppSettings.setNameDaysEnabled(nameDays.isSelected());
        AppSettings.setNameDayCalendar(nameDayCalendar.getValue());
        applyFileAssociation();
        Theme.apply(theme.getValue());
    }

    /** Meldet {@code .chronik} bei Windows an bzw. ab, wenn der Haken geändert wurde. */
    private void applyFileAssociation() {
        boolean wanted = fileAssociation.isSelected();
        if (!FileAssociation.isAvailable() || wanted == AppSettings.isFileAssociationEnabled()) {
            return;
        }
        AppSettings.setFileAssociationEnabled(wanted);
        try {
            if (wanted) {
                FileAssociation.register();
            } else {
                FileAssociation.unregister();
            }
        } catch (IOException e) {
            Dialogs.error(getOwner(), "Windows-Verknüpfung",
                    wanted ? "„.chronik“ konnte nicht bei Windows angemeldet werden."
                            : "Die Verknüpfung konnte nicht aus Windows entfernt werden.", e);
        }
    }

    /** Auch eine nur eingetippte (noch nicht mit Enter bestätigte) Zahl übernehmen. */
    private int undoStepsInput() {
        try {
            int value = Integer.parseInt(maxUndoSteps.getEditor().getText().trim());
            return Math.max(AppSettings.MIN_UNDO_STEPS_SETTING, Math.min(AppSettings.MAX_UNDO_STEPS_SETTING, value));
        } catch (NumberFormatException e) {
            return maxUndoSteps.getValue();
        }
    }
}
