package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

/**
 * Einstellungen der Anwendung, nach Bereichen gruppiert. Neue Einstellungen werden als
 * weitere Zeile im passenden Bereich (oder als neuer Bereich) ergänzt.
 * <p>
 * Liefert {@code true}, wenn mit OK bestätigt und gespeichert wurde.
 */
public class SettingsDialog extends Dialog<Boolean> {

    private final CheckBox openLastFile =
            new CheckBox("Beim Programmstart die zuletzt geöffnete Chronik direkt öffnen");
    private final Spinner<Integer> maxUndoSteps = new Spinner<>();
    private final ComboBox<Theme> theme = new ComboBox<>();

    private final GridPane grid = new GridPane();
    private int row;

    public SettingsDialog(Window owner) {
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

        section("Allgemein");
        grid.add(openLastFile, 0, row++, 2, 1);

        section("Darstellung");
        grid.add(new Label("Farbschema:"), 0, row);
        grid.add(theme, 1, row++);

        section("Bearbeiten");
        grid.add(new Label("Maximale Anzahl Rückgängig-Schritte:"), 0, row);
        grid.add(maxUndoSteps, 1, row++);

        getDialogPane().setContent(grid);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        setResultConverter(button -> {
            if (button != ButtonType.OK) {
                return false;
            }
            save();
            return true;
        });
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
        Theme.apply(theme.getValue());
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
