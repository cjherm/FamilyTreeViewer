package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.AppIcon;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.Theme;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.settings.SettingsDialog;
import cjherm.familytreeviewer.windows.Restart;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;
import javafx.stage.Stage;

import java.io.File;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Start window ("main menu") with logo and the actions continue, open, new, settings and quit; it looks like the
 * closed book: leather with a stitched seam, brass corners and the title embossed in brass.
 * At the bottom the user can choose to open the last chronicle directly on the next start and
 * skip the start window (can be undone in the settings).
 */
public class StartWindow {

    private static final double BUTTON_WIDTH = 200;
    private static final double LOGO_SIZE = 110;
    /** Brass corners of the cover, like those of the open book. */
    private static final double CORNER = 26;
    /** Same text as in the settings. */

    private final Stage stage;
    private final BiPredicate<File, Stage> onOpenFile;
    private final Predicate<Stage> onNewFile;
    private final Predicate<Stage> onOpenSample;

    /**
     * @param stage      the window in which the start screen is shown
     * @param onOpenFile opens the chosen .ged file (second argument: this window as owner for
     *                   error messages); returns {@code true} on success, then the start
     *                   window closes
     * @param onNewFile  creates a new chronicle (argument: this window as owner); {@code true} on success
     * @param onOpenSample opens the sample chronicle (argument: this window as owner), {@code true} on success;
     *                   {@code null} if there is none
     */
    public StartWindow(Stage stage, BiPredicate<File, Stage> onOpenFile, Predicate<Stage> onNewFile,
                       Predicate<Stage> onOpenSample) {
        this.stage = stage;
        this.onOpenFile = onOpenFile;
        this.onNewFile = onNewFile;
        this.onOpenSample = onOpenSample;
    }

    public void show() {
        Label title = Styles.label("FamilyTreeViewer", "cover-title");
        Label version = Styles.label(Texts.get("about.version", AppVersion.version()), "cover-version");

        Button continueButton = createButton(Texts.get("start.continue"));
        Styles.style(continueButton, "cover-main");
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

        Button sampleButton = createButton(Texts.get("start.sample"));
        sampleButton.setTooltip(new Tooltip(Texts.get("start.sampleTooltip")));
        sampleButton.setOnAction(e -> {
            if (onOpenSample.test(stage)) {
                stage.close();
            }
        });
        sampleButton.setVisible(onOpenSample != null);
        sampleButton.setManaged(onOpenSample != null);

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
        Hyperlink manual = new Hyperlink(Texts.get("manual.title"));
        manual.setOnAction(e -> Help.showManual(stage));
        HBox links = new HBox(14, manual, about);
        links.setAlignment(Pos.CENTER);

        VBox root = new VBox(12);
        Image logo = AppIcon.logo();
        if (logo != null) {
            ImageView logoView = new ImageView(logo);
            logoView.setFitWidth(LOGO_SIZE);
            logoView.setFitHeight(LOGO_SIZE);
            logoView.setSmooth(true);
            root.getChildren().add(logoView);
        }
        Node ornament = BookParts.ornament();
        root.getChildren().addAll(title, version, ornament, continueButton, openButton, newButton, sampleButton,
                settingsButton, exitButton, autoOpen, links);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30, 34, 24, 34));
        VBox.setMargin(title, new Insets(6, 0, -10, 0));
        VBox.setMargin(ornament, new Insets(2, 0, 6, 0));
        VBox.setMargin(autoOpen, new Insets(10, 0, 0, 0));

        // the seam and the four brass corners lie on top, without catching the mouse
        Region stitch = Styles.style(new Region(), "cover-stitch");
        stitch.setMouseTransparent(true);
        StackPane cover = new StackPane(root, stitch,
                corner(Pos.TOP_LEFT, false, 0, 0, CORNER, 0, 0, CORNER),
                corner(Pos.TOP_RIGHT, false, 0, 0, CORNER, 0, CORNER, CORNER),
                corner(Pos.BOTTOM_LEFT, true, 0, 0, CORNER, CORNER, 0, CORNER),
                corner(Pos.BOTTOM_RIGHT, true, CORNER, 0, CORNER, CORNER, 0, CORNER));
        cover.getStyleClass().addAll(Theme.BOOK_WINDOW, "start-window");

        stage.setTitle("FamilyTreeViewer");
        stage.setScene(new Scene(cover, 380, onOpenSample == null ? 600 : 648));
        Help.addKey(stage.getScene(), "start-window");
        stage.setResizable(false);
        stage.show();
    }

    private static Node corner(Pos position, boolean low, double... points) {
        Polygon corner = Styles.style(new Polygon(points), "book-corner");
        if (low) {
            corner.getStyleClass().add("low");
        }
        corner.setMouseTransparent(true);
        StackPane.setAlignment(corner, position);
        return corner;
    }

    private static Button createButton(String text) {
        Button button = new Button(text);
        button.setPrefWidth(BUTTON_WIDTH);
        return button;
    }

    /** The same settings as in the main window. */
    private void openSettings() {
        SettingsDialog dialog = new SettingsDialog(stage);
        dialog.showAndWait();
        if (dialog.stagedUpdate() != null && UpdateInstall.start(stage, dialog.stagedUpdate())) {
            Platform.exit();
        } else if (dialog.restartRequested()) {
            Log.info("app", "Restarting");
            Restart.request(null);
            Platform.exit();
        }
    }

    private void openGedFile() {
        File file = ChronicleFileChooser.showOpenDialog(stage, ChronicleNameDialog.baseFolder());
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
