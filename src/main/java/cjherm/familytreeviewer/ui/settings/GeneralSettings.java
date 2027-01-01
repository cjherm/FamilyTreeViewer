package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.update.UpdateFlow;
import cjherm.familytreeviewer.windows.Restart;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/** "General": open the last chronicle on start, the language (add and remove own language files), the version. */
final class GeneralSettings implements SettingsSection {

    /** Width of the language selection, so long names of added languages do not squeeze the dialog. */
    private static final double LANGUAGE_WIDTH = 170;

    private final CheckBox openLastFile = new CheckBox(Texts.get("start.autoOpen"));
    private final CheckBox onThisDay = new CheckBox(Texts.get("settings.onThisDay"));
    private final CheckBox lifeText = new CheckBox(Texts.get("settings.lifeText"));
    private final ComboBox<Texts.Language> language = new ComboBox<>();
    private final Supplier<Window> dialog;
    private final Window owner;
    private boolean restartRequested;

    /**
     * @param dialog the settings dialog's window, for questions while it is open
     * @param owner  the window the settings belong to, for messages after OK
     */
    GeneralSettings(Supplier<Window> dialog, Window owner) {
        this.dialog = dialog;
        this.owner = owner;
    }

    @Override
    public void addTo(SettingsGrid grid) {
        openLastFile.setSelected(AppSettings.isOpenLastFileOnStartup());
        onThisDay.setSelected(AppSettings.isOnThisDay());
        lifeText.setSelected(AppSettings.isLifeText());
        language.getItems().setAll(Texts.languages());
        language.setValue(language.getItems().stream()
                .filter(l -> l.id().equals(AppSettings.getLanguage())).findFirst()
                .orElse(Texts.language()));
        Button addLanguage = new Button(Texts.get("settings.addLanguage"));
        addLanguage.setOnAction(e -> addLanguage());
        Button removeLanguage = new Button(Texts.get("common.remove"));
        removeLanguage.disableProperty().bind(Bindings.createBooleanBinding(
                () -> language.getValue() == null || !language.getValue().isImported(), language.valueProperty()));
        removeLanguage.setOnAction(e -> removeLanguage());
        // fixed width: a long name of an added language must not squeeze the other columns
        language.setPrefWidth(LANGUAGE_WIDTH);
        language.setMaxWidth(LANGUAGE_WIDTH);
        addLanguage.setMinWidth(Region.USE_PREF_SIZE);
        removeLanguage.setMinWidth(Region.USE_PREF_SIZE);

        grid.help("settings-general");
        grid.section(Texts.get("settings.general"));
        grid.wide(openLastFile);
        grid.hint(Texts.get("settings.autoOpenHint"));
        grid.wide(onThisDay);
        grid.hint(Texts.get("settings.onThisDayHint"));
        grid.wide(lifeText);
        grid.hint(Texts.get("settings.lifeTextHint"));
        grid.help("settings-language");
        grid.row(Texts.get("settings.language"), new HBox(8, language, addLanguage, removeLanguage));
        grid.hint(Texts.get("settings.languageHint"));
        grid.help("updates");
        grid.row(Texts.get("settings.version"), new Label(UpdateFlow.currentVersion()));
    }

    @Override
    public void save() {
        AppSettings.setOpenLastFileOnStartup(openLastFile.isSelected());
        AppSettings.setOnThisDay(onThisDay.isSelected());
        AppSettings.setLifeText(lifeText.isSelected());
        applyLanguage();
    }

    /**
     * Adds a language file chosen by the user: files that are no language file for this program
     * are rejected; incomplete ones are added after a question (missing texts appear in English).
     */
    private void addLanguage() {
        Window window = dialog.get();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Texts.get("language.chooseTitle"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Texts.get("language.fileFilter"), "*.xml"));
        File chosen = chooser.showOpenDialog(window);
        if (chosen == null) {
            return;
        }
        Path file = chosen.toPath();
        Texts.Check check;
        try {
            check = Texts.inspect(file);
        } catch (IOException e) {
            Dialogs.error(window, e, "language.addTitle", "language.invalidHeader");
            return;
        }
        if (!check.missing().isEmpty()) {
            ButtonType add = Dialogs.button(Texts.get("language.addAnyway"), ButtonBar.ButtonData.YES);
            if (Dialogs.ask(window, Alert.AlertType.WARNING, Texts.get("language.addTitle"),
                    Texts.get("language.incompleteHeader", check.name()),
                    Texts.get("language.incompleteText", check.missing().size(), check.total()),
                    add, Dialogs.cancelButton()) != add) {
                return;
            }
        }
        if (Texts.isImported(file)) {
            ButtonType replace = Dialogs.button(Texts.get("language.replace"), ButtonBar.ButtonData.YES);
            if (Dialogs.ask(window, Alert.AlertType.CONFIRMATION, Texts.get("language.addTitle"),
                    Texts.get("language.replaceHeader", file.getFileName()), Texts.get("language.replaceText"),
                    replace, Dialogs.cancelButton()) != replace) {
                return;
            }
        }
        try {
            Texts.Language added = Texts.importLanguage(file);
            language.getItems().setAll(Texts.languages());
            language.setValue(language.getItems().stream().filter(l -> l.id().equals(added.id())).findFirst()
                    .orElse(null));
        } catch (IOException e) {
            Dialogs.failure(window, e, "language.addTitle", Texts.get("language.copyFailed"),
                    Texts.get("language.copyFailedText"), ButtonType.OK);
        }
    }

    /** Lists language files that are rejected or incomplete (they are read anew each time the settings open). */
    void showLanguageProblems() {
        List<String> problems = Texts.problems();
        if (!problems.isEmpty()) {
            Dialogs.ask(dialog.get(), Alert.AlertType.WARNING,
                    Texts.get("language.problemsTitle"), Texts.get("language.problemsHeader"),
                    String.join("\n\n", problems), ButtonType.OK);
        }
    }

    /** Removes the selected added language; if it was the stored language, the default language is stored. */
    private void removeLanguage() {
        Window window = dialog.get();
        Texts.Language selected = language.getValue();
        ButtonType remove = Dialogs.dangerButton(Texts.get("language.removeButton"), ButtonBar.ButtonData.YES);
        ButtonType cancel = Dialogs.cancelButton();
        if (Dialogs.askSafely(window, Alert.AlertType.CONFIRMATION, Texts.get("language.removeTitle"),
                Texts.get("language.removeHeader", selected), Texts.get("language.removeText"),
                cancel, remove, cancel) != remove) {
            return;
        }
        try {
            Texts.removeLanguage(selected);
        } catch (IOException e) {
            Dialogs.failure(window, e, "language.removeTitle", Texts.get("language.removeFailed", selected.name()),
                    Texts.get("language.removeFailedText"), ButtonType.OK);
            return;
        }
        if (selected.id().equals(AppSettings.getLanguage())) {
            AppSettings.setLanguage(Texts.DEFAULT_FILE);
        }
        language.getItems().setAll(Texts.languages());
        language.setValue(language.getItems().stream().filter(l -> l.id().equals(AppSettings.getLanguage()))
                .findFirst().orElse(language.getItems().get(0)));
    }

    /** Whether the user chose to restart now after changing the language. */
    boolean restartRequested() {
        return restartRequested;
    }

    /**
     * Stores a changed language and tells the user that it applies after a restart; in the built .exe it offers
     * to restart right away (see {@link #restartRequested}).
     */
    private void applyLanguage() {
        Texts.Language chosen = language.getValue();
        if (chosen == null || chosen.id().equals(AppSettings.getLanguage())) {
            return;
        }
        if (chosen.path() != null) {
            try {
                Texts.inspect(chosen.path()); // may have been deleted or changed since the settings opened
            } catch (IOException e) {
                Dialogs.failure(owner, e, "settings.languageTitle",
                        Texts.get("language.unavailableHeader", chosen.name()),
                        Texts.get("language.unavailableText", chosen.path().getFileName()), ButtonType.OK);
                return;
            }
        }
        AppSettings.setLanguage(chosen.id());
        if (!Restart.isAvailable()) {
            Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("settings.languageTitle"),
                    Texts.get("settings.languageChanged", chosen.name()), Texts.get("settings.languageRestart"),
                    ButtonType.OK);
            return;
        }
        ButtonType now = Dialogs.button(Texts.get("settings.restartNow"), ButtonBar.ButtonData.OK_DONE);
        ButtonType later = Dialogs.button(Texts.get("settings.restartLater"), ButtonBar.ButtonData.CANCEL_CLOSE);
        restartRequested = Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, Texts.get("settings.languageTitle"),
                Texts.get("settings.languageChanged", chosen.name()), Texts.get("settings.languageRestartAsk"),
                now, later) == now;
        Log.info("settings", "Language changed, restart " + (restartRequested ? "now" : "later"));
    }
}
