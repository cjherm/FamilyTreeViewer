package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Asks how a newly arising {@link Conflict} should be resolved.
 */
public final class ConflictDialog {

    private ConflictDialog() {
    }

    /** @return the chosen resolution, or empty on "Cancel" */
    public static Optional<Conflict.Resolution> ask(Window owner, Conflict conflict) {
        Person person = conflict.person();
        boolean children = conflict.type() == Conflict.Type.NO_CHILDREN;
        String kind = children ? "children" : "siblings";
        String flag = Texts.get("conflict.flag." + kind);
        String entries = Texts.get("conflict.entries." + kind);
        String list = conflict.others().stream()
                .map(p -> "• " + PersonFormat.nameWithLifespan(p))
                .collect(Collectors.joining("\n"));

        String situation = Texts.get("conflict.situation." + kind, PersonFormat.fullName(person),
                Texts.count("count.children", conflict.others().size()));
        String flagRight = Texts.get("conflict.flagRight." + kind, PersonFormat.fullName(person));

        ButtonType flagRightButton = new ButtonType(Texts.get("conflict.flagRightButton", flag), ButtonBar.ButtonData.LEFT);
        ButtonType entriesRightButton = new ButtonType(Texts.get("conflict.entriesRightButton", entries),
                ButtonBar.ButtonData.LEFT);
        ButtonType keepBothButton = new ButtonType(Texts.get("conflict.keepBoth"), ButtonBar.ButtonData.LEFT);
        ButtonType cancelButton = Dialogs.cancelButton();

        Label text = new Label(Texts.get("conflict.text", situation, list, flag, flagRight, entries));
        text.setWrapText(true);
        text.setMaxWidth(520);

        Alert alert = new Alert(Alert.AlertType.WARNING, "", flagRightButton, entriesRightButton,
                keepBothButton, cancelButton);
        alert.initOwner(owner);
        alert.setTitle(Texts.get("conflict.title"));
        alert.setHeaderText(Texts.get("conflict.header", flag));
        alert.getDialogPane().setContent(new VBox(text));

        ButtonType result = alert.showAndWait().orElse(cancelButton);
        if (result == flagRightButton) {
            return Optional.of(Conflict.Resolution.FLAG_IS_RIGHT);
        }
        if (result == entriesRightButton) {
            return Optional.of(Conflict.Resolution.ENTRIES_ARE_RIGHT);
        }
        if (result == keepBothButton) {
            return Optional.of(Conflict.Resolution.KEEP_BOTH);
        }
        return Optional.empty();
    }
}
