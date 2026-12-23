package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.AppIcon;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.Toast;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * "About FamilyTreeViewer" (user's wish 2026-12-18): name, version, copyright, the program's licence (GPL-3.0, with
 * the notices it asks for: no warranty, where the licence and the source are), a short privacy note, and the software
 * and data of others with their licences. Licence texts are shown from the program's resources, so they work offline.
 */
final class AboutDialog {

    /** The author's name as on GitHub (user's choice). */
    private static final String AUTHOR = "cjherm";
    private static final String FIRST_YEAR = "2026";
    private static final String REPOSITORY = "https://github.com/cjherm/FamilyTreeViewer";
    private static final String ISSUES = REPOSITORY + "/issues";
    private static final String OSM_COPYRIGHT = "https://www.openstreetmap.org/copyright";
    private static final String NAME_DAYS_SOURCE = "https://en.wikipedia.org/wiki/Name_days_in_Poland";
    private static final String CC_BY_SA = "https://creativecommons.org/licenses/by-sa/4.0/";
    private static final String LEGAL = "/cjherm/familytreeviewer/legal/";
    private static final double LOGO_SIZE = 64;

    private AboutDialog() {
    }

    static void show(Window owner) {
        Log.info("ui", "About dialog shown");
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(Texts.get("about.title"));

        // logo, name and version embossed in the leather head
        ImageView logoView = null;
        Image logo = AppIcon.logo();
        if (logo != null) {
            logoView = new ImageView(logo);
            logoView.setFitWidth(LOGO_SIZE);
            logoView.setFitHeight(LOGO_SIZE);
            logoView.setSmooth(true);
        }
        dialog.setGraphic(null);
        dialog.getDialogPane().setHeader(BookParts.dialogHeader(logoView, "FamilyTreeViewer",
                Texts.get("about.version", AppVersion.version()) + " · " + Texts.get("about.built", builtText())));

        Label licence = wrapped(Texts.get("about.licence"));
        FlowPane ownLinks = links(
                licenceLink(owner, Texts.get("about.showLicence"), "GPL-3.0", "gpl-3.0.txt"),
                webLink(Texts.get("about.sourceCode"), REPOSITORY),
                webLink(Texts.get("about.reportBug"), ISSUES));

        VBox content = new VBox(10,
                new Label("© " + FIRST_YEAR + " " + AUTHOR),
                licence,
                ownLinks,
                new Separator(),
                bold(Texts.get("about.privacyTitle")),
                wrapped(Texts.get("about.privacyText")),
                new Separator(),
                bold(Texts.get("about.thirdPartyTitle")),
                thirdParty(Texts.get("about.javafx", System.getProperty("javafx.runtime.version", "")),
                        Texts.get("about.licence.gpl2ce"),
                        licenceLink(owner, Texts.get("about.showLicence"), "JavaFX", "gpl-2.0-classpath-exception.txt")),
                thirdParty(Texts.get("about.java", System.getProperty("java.vendor", ""),
                        System.getProperty("java.version", "")), Texts.get("about.javaLicence"), runtimeLegalLink()),
                thirdParty(Texts.get("about.icons"), Texts.get("about.licence.apache"),
                        licenceLink(owner, Texts.get("about.showLicence"), "Apache License 2.0", "apache-2.0.txt")),
                thirdParty(Texts.get("about.jna"), Texts.get("about.licence.apache"),
                        licenceLink(owner, Texts.get("about.showLicence"), "Apache License 2.0", "apache-2.0.txt")),
                thirdParty(Texts.get("about.pdfbox"), Texts.get("about.licence.apache"),
                        licenceLink(owner, Texts.get("about.showLicence"), "Apache License 2.0", "apache-2.0.txt")),
                thirdParty(Texts.get("about.fonts"), Texts.get("about.licence.ofl"),
                        links(licenceLink(owner, "Cormorant Garamond", "Cormorant Garamond – SIL Open Font License 1.1",
                                        "ofl-cormorant-garamond.txt"),
                                licenceLink(owner, "Alegreya Sans", "Alegreya Sans – SIL Open Font License 1.1",
                                        "ofl-alegreya-sans.txt"))),
                thirdParty(Texts.get("about.maps"), Texts.get("about.licence.odbl"),
                        webLink(Texts.get("about.moreInfo"), OSM_COPYRIGHT)),
                thirdParty(Texts.get("about.nameDays"), Texts.get("about.licence.ccBySa"),
                        links(webLink(Texts.get("about.source"), NAME_DAYS_SOURCE),
                                webLink(Texts.get("about.licenceLink"), CC_BY_SA))));
        content.setPadding(new Insets(16));
        content.setPrefWidth(520);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(520);
        dialog.getDialogPane().setContent(scroll);

        ButtonType logs = Dialogs.button(Texts.get("about.openLogs"), ButtonBar.ButtonData.LEFT);
        ButtonType copy = Dialogs.button(Texts.get("about.copyInfo"), ButtonBar.ButtonData.LEFT);
        ButtonType close = Dialogs.closeButton();
        dialog.getDialogPane().getButtonTypes().addAll(logs, copy, close);
        // these two act without closing the dialog
        ((Button) dialog.getDialogPane().lookupButton(logs)).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            e.consume();
            Dialogs.openLogFolder(dialog.getDialogPane().getScene().getWindow());
        });
        ((Button) dialog.getDialogPane().lookupButton(copy)).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            e.consume();
            ClipboardContent info = new ClipboardContent();
            info.putString(systemInfo());
            Clipboard.getSystemClipboard().setContent(info);
            Log.info("ui", "About: system info copied");
            Toast.show(dialog.getDialogPane().getScene().getWindow(), Texts.get("about.copied"));
        });
        dialog.showAndWait();
    }

    /** Version and system, for a bug report (no personal data). */
    static String systemInfo() {
        return "FamilyTreeViewer " + AppVersion.version() + " (" + builtText() + ")\n"
                + "Java " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")\n"
                + "JavaFX " + System.getProperty("javafx.runtime.version") + "\n"
                + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")\n"
                + "Locale " + Locale.getDefault().toLanguageTag();
    }

    private static String builtText() {
        if (AppVersion.built() == null) {
            return "-";
        }
        return DateTimeFormatter.ofPattern(Texts.get("common.dateTimeFormat"))
                .format(AppVersion.built().atZone(ZoneId.systemDefault()));
    }

    /** One entry of the software and data of others: what, licence, link(s). */
    private static Node thirdParty(String what, String licence, Node link) {
        VBox box = new VBox(2, wrapped(what), Styles.hint(licence), link);
        box.setPadding(new Insets(0, 0, 4, 0));
        return box;
    }

    /** The folder with the licence terms of the bundled Java runtime, if the program runs from its exe. */
    private static Node runtimeLegalLink() {
        String exe = System.getProperty("jpackage.app-path");
        Path legal = exe == null ? null : Path.of(exe).getParent().resolve("runtime").resolve("legal");
        if (legal == null || !Files.isDirectory(legal)) {
            return new Label();
        }
        Hyperlink link = new Hyperlink(Texts.get("about.openRuntimeLegal"));
        link.setOnAction(e -> Browser.openFile(legal));
        return link;
    }

    private static Hyperlink webLink(String text, String url) {
        Hyperlink link = new Hyperlink(text);
        link.setOnAction(e -> Browser.open(url));
        return link;
    }

    /** Shows a licence text from the resources in a window of its own. */
    private static Hyperlink licenceLink(Window owner, String text, String title, String resource) {
        Hyperlink link = new Hyperlink(text);
        link.setOnAction(e -> showText(link.getScene() == null ? owner : link.getScene().getWindow(), title, resource));
        return link;
    }

    private static void showText(Window owner, String title, String resource) {
        String text;
        try (InputStream in = AboutDialog.class.getResourceAsStream(LEGAL + resource)) {
            text = in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.warn("ui", "Licence text not readable: " + resource, e);
            text = "";
        }
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.setWrapText(true);
        area.setStyle("-fx-font-family: monospace;");
        area.setPrefSize(640, 520);
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(title);
        Dialogs.bookHeader(dialog);
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(area);
        dialog.getDialogPane().getButtonTypes().add(Dialogs.closeButton());
        dialog.showAndWait();
    }

    private static FlowPane links(Node... links) {
        FlowPane pane = new FlowPane(4, 0, links);
        pane.setPadding(new Insets(0, 0, 0, -4)); // hyperlinks have their own padding
        return pane;
    }

    private static Label wrapped(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        return label;
    }

    private static Label bold(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold;");
        return label;
    }
}
