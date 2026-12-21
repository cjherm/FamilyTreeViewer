package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.ChronicleName;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.windows.KnownFolders;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Asks for the name of a chronicle when it is created or saved under a new name (see {@link ChronicleName}): a text
 * field and a red hint while the name cannot be used. Where it was saved is said afterwards
 * ({@link #showCreated}).
 */
public final class ChronicleNameDialog {

    /**
     * Width of the text in the "created"/"moved" message: wide enough for a usual path in one line (user's wish),
     * longer ones wrap.
     */
    private static final double MESSAGE_WIDTH = 640;

    private ChronicleNameDialog() {
    }

    /** The folder of all chronicles: {@code FamilyTreeViewer} in the user's documents. */
    public static Path baseFolder() {
        return ChronicleName.baseFolder(KnownFolders.documents());
    }

    /**
     * Asks for a name.
     *
     * @param create     {@code true} for a new chronicle ("Create"), {@code false} for saving one ("Save")
     * @param suggestion the name in the field at the start (may be empty)
     * @param base       the folder of all chronicles
     * @return the name, or empty on "Cancel"
     */
    public static Optional<String> ask(Window owner, boolean create, String suggestion, Path base) {
        Dialog<String> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(Texts.get(create ? "chronicleName.newTitle" : "chronicleName.saveTitle"));
        dialog.setHeaderText(Texts.get("chronicleName.header"));
        Dialogs.bookHeader(dialog);

        TextField field = new TextField(suggestion);
        field.setPromptText(Texts.get("chronicleName.prompt"));
        Label problem = Styles.label("", Styles.CONFLICT_TEXT);
        problem.setWrapText(true);
        VBox content = new VBox(6, Styles.label(Texts.get("chronicleName.label"), Styles.SECONDARY), field, problem);
        content.setPrefWidth(480);
        dialog.getDialogPane().setContent(content);

        ButtonType ok = Dialogs.button(Texts.get(create ? "chronicleName.create" : "chronicleName.save"),
                ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok, Dialogs.cancelButton());
        Node okButton = dialog.getDialogPane().lookupButton(ok);

        Runnable check = () -> {
            String name = field.getText();
            Optional<ChronicleName.Problem> found = ChronicleName.check(name, base);
            okButton.setDisable(found.isPresent());
            String hint = found.filter(p -> p != ChronicleName.Problem.EMPTY).map(ChronicleNameDialog::text).orElse("");
            show(problem, hint);
        };
        field.textProperty().addListener((obs, old, text) -> check.run());
        check.run();
        dialog.setOnShown(e -> {
            field.requestFocus();
            field.end();
        });
        dialog.setResultConverter(button -> button == ok ? field.getText() : null);
        return dialog.showAndWait();
    }

    /** "Chronicle "X" was created in …": after a chronicle got its folder. */
    public static void showCreated(Window owner, String name, Path folder) {
        Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("chronicleName.createdTitle"), null,
                message(Texts.get("chronicleName.created", name, folder)), ButtonType.OK);
    }

    /** "Chronicle "X" was moved to …". */
    static void showMoved(Window owner, String name, Path folder) {
        Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("chronicleName.movedTitle"), null,
                message(Texts.get("chronicleName.moved", name, folder)), ButtonType.OK);
    }

    /** The text of a message, {@link #MESSAGE_WIDTH} wide. */
    private static Label message(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setPrefWidth(MESSAGE_WIDTH);
        return label;
    }

    private static String text(ChronicleName.Problem problem) {
        return switch (problem) {
            case EMPTY -> "";
            case INVALID_CHARACTERS -> Texts.get("chronicleName.invalidCharacters");
            case TRAILING_DOT -> Texts.get("chronicleName.trailingDot");
            case RESERVED -> Texts.get("chronicleName.reserved");
            case TOO_LONG -> Texts.get("chronicleName.tooLong", ChronicleName.MAX_LENGTH);
            case EXISTS -> Texts.get("chronicleName.exists");
        };
    }

    private static void show(Label label, String text) {
        label.setText(text);
        label.setVisible(!text.isEmpty());
        label.setManaged(!text.isEmpty());
    }
}
