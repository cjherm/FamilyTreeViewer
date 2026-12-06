package de.familytreeviewer.ui;

import de.familytreeviewer.model.Conflict;
import de.familytreeviewer.model.Person;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Fragt nach, wie ein neu entstehender {@link Conflict} aufgelöst werden soll.
 */
final class ConflictDialog {

    private ConflictDialog() {
    }

    /** @return die gewählte Auflösung, oder leer bei „Abbrechen“ */
    static Optional<Conflict.Resolution> ask(Window owner, Conflict conflict) {
        Person person = conflict.person();
        boolean children = conflict.type() == Conflict.Type.NO_CHILDREN;
        String flag = children ? "Hat keine Kinder" : "Hat keine Geschwister";
        String entries = children ? "Kinder" : "Geschwister";
        String list = conflict.others().stream()
                .map(p -> "• " + PersonFormat.nameWithLifespan(p))
                .collect(Collectors.joining("\n"));

        String situation = children
                ? "Für " + person.getFullName() + " sind in der Chronik " + count(conflict) + " eingetragen:"
                : "Die Eltern von " + person.getFullName() + " haben laut Chronik weitere Kinder:";

        String flagRight = children
                ? "Die Kinder werden aus den Familien von " + person.getFullName()
                  + " entfernt – damit auch beim jeweiligen Partner."
                : "Die Geschwister werden aus der Familie der Eltern entfernt "
                  + "und haben danach diese Eltern nicht mehr.";

        ButtonType flagRightButton = new ButtonType("„" + flag + "“ stimmt", ButtonBar.ButtonData.LEFT);
        ButtonType entriesRightButton = new ButtonType("Die " + entries + " stimmen", ButtonBar.ButtonData.LEFT);
        ButtonType keepBothButton = new ButtonType("Beides behalten", ButtonBar.ButtonData.LEFT);
        ButtonType cancelButton = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);

        Label text = new Label(situation + "\n" + list + "\n\nWas ist richtig?\n\n"
                + "„" + flag + "“ stimmt:\n    " + flagRight + "\n\n"
                + "Die " + entries + " stimmen:\n    „" + flag + "“ wird nicht gesetzt.\n\n"
                + "Beides behalten:\n    Beide Einträge werden rot als „Konflikt“ markiert "
                + "und können später geklärt werden.");
        text.setWrapText(true);
        text.setMaxWidth(520);

        Alert alert = new Alert(Alert.AlertType.WARNING, "", flagRightButton, entriesRightButton,
                keepBothButton, cancelButton);
        alert.initOwner(owner);
        alert.setTitle("Konflikt");
        alert.setHeaderText("„" + flag + "“ widerspricht der Chronik");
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

    private static String count(Conflict conflict) {
        int n = conflict.others().size();
        return n == 1 ? "1 Kind" : n + " Kinder";
    }
}
