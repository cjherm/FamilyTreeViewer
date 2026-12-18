package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.AppIcon;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.settings.SettingsDialog;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.File;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Start window ("main menu") with logo and the actions continue, open, new, settings and quit.
 * At the bottom the user can choose to open the last chronicle directly on the next start and
 * skip the start window (can be undone in the settings).
 */
public class StartWindow {

    private static final double BUTTON_WIDTH = 200;
    private static final double LOGO_SIZE = 120;
    /** Same text as in the settings. */

    private final Stage stage;
    private final BiPredicate<File, Stage> onOpenFile;
    private final Predicate<Stage> onNewFile;

    /**
     * @param stage      the window in which the start screen is shown
     * @param onOpenFile opens the chosen .ged file (second argument: this window as owner for
     *                   error messages); returns {@code true} on success, then the start
     *                   window closes
     * @param onNewFile  creates a new chronicle (argument: this window as owner); {@code true} on success
     */
    public StartWindow(Stage stage, BiPredicate<File, Stage> onOpenFile, Predicate<Stage> onNewFile) {
        this.stage = stage;
        this.onOpenFile = onOpenFile;
        this.onNewFile = onNewFile;
    }

    public void show() {
        Label title = new Label("FamilyTreeViewer " + AppVersion.version());
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");

        Button continueButton = createButton(Texts.get("start.continue"));
        File lastFile = AppSettings.getLastFile();
        if (lastFile != null) {
            continueButton.setTooltip(new Tooltip(lastFile.getAbsolutePath()));
            continueButton.setOnAction(e -> open(lastFile));
        } else {
            continueButton.setDisable(true);
        }

        Button openButton = createButton(Texts.get("start.open"));
        openButton.setOnAction(e -> openGedFile());

        Button newButton = createButton(Texts.get("start.new"));
        newButton.setOnAction(e -> {
            if (onNewFile.test(stage)) {
                stage.close();
            }
        });

        Button settingsButton = createButton(Texts.get("start.settings"));

        Button exitButton = createButton(Texts.get("start.exit"));
        exitButton.setOnAction(e -> Platform.exit());

        CheckBox autoOpen = new CheckBox(Texts.get("start.autoOpen"));
        autoOpen.setSelected(AppSettings.isOpenLastFileOnStartup());
        autoOpen.setOnAction(e -> AppSettings.setOpenLastFileOnStartup(autoOpen.isSelected()));
        autoOpen.setTooltip(new Tooltip(Texts.get("start.autoOpenTooltip")));
        settingsButton.setOnAction(e -> {
            openSettings();
            autoOpen.setSelected(AppSettings.isOpenLastFileOnStartup()); // may have changed there
        });

        Hyperlink about = new Hyperlink(Texts.get("about.menu"));
        about.setOnAction(e -> AboutDialog.show(stage));

        VBox root = new VBox(12);
        Image logo = AppIcon.logo();
        if (logo != null) {
            ImageView logoView = new ImageView(logo);
            logoView.setFitWidth(LOGO_SIZE);
            logoView.setFitHeight(LOGO_SIZE);
            logoView.setSmooth(true);
            root.getChildren().add(logoView);
        }
        root.getChildren().addAll(title, continueButton, openButton, newButton, settingsButton, exitButton, autoOpen,
                about);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(24, 30, 20, 30));
        VBox.setMargin(title, new Insets(0, 0, 12, 0));
        VBox.setMargin(autoOpen, new Insets(14, 0, 0, 0));

        stage.setTitle("FamilyTreeViewer");
        stage.setScene(new Scene(root, 360, 510));
        stage.setResizable(false);
        stage.show();
    }

    private static Button createButton(String text) {
        Button button = new Button(text);
        button.setPrefWidth(BUTTON_WIDTH);
        return button;
    }

    /** The same settings as in the main window; there is no chronicle open, so it holds no name days. */
    private void openSettings() {
        SettingsDialog dialog = new SettingsDialog(stage, 0);
        dialog.showAndWait();
        if (dialog.stagedUpdate() != null && UpdateInstall.start(stage, dialog.stagedUpdate())) {
            Platform.exit();
        }
    }

    private void openGedFile() {
        File file = ChronicleFileChooser.showOpenDialog(stage);
        if (file != null) {
            open(file);
        }
    }

    private void open(File file) {
        if (onOpenFile.test(file, stage)) {
            stage.close();
        }
    }
}
