package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.scene.control.Alert;
import javafx.stage.Window;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/**
 * Asks how a newly arising {@link Conflict} should be resolved: three large answers, each with a line saying what
 * happens.
 */
public final class ConflictDialog {

    private static final List<Conflict.Resolution> ANSWERS = List.of(Conflict.Resolution.FLAG_IS_RIGHT,
            Conflict.Resolution.ENTRIES_ARE_RIGHT, Conflict.Resolution.KEEP_BOTH);

    private ConflictDialog() {
    }

    /** @return the chosen resolution, or empty on "Cancel" */
    public static Optional<Conflict.Resolution> ask(Window owner, Conflict conflict) {
        Person person = conflict.person();
        String kind = conflict.type() == Conflict.Type.NO_CHILDREN ? "children" : "siblings";
        String name = PersonFormat.fullName(person);
        String flag = Texts.get("conflict.flag." + kind);
        String list = conflict.others().stream()
                .map(p -> "• " + PersonFormat.nameWithLifespan(p))
                .collect(Collectors.joining("\n"));

        List<Dialogs.Choice> choices = List.of(
                new Dialogs.Choice(Texts.get("conflict.flagIsRight." + kind, name),
                        Texts.get("conflict.flagRight." + kind, name)),
                new Dialogs.Choice(Texts.get("conflict.entriesAreRight." + kind, name),
                        Texts.get("conflict.entriesRightDetail", flag)),
                new Dialogs.Choice(Texts.get("conflict.keepBoth"), Texts.get("conflict.keepBothDetail")));
        OptionalInt answer = Dialogs.choose(owner, Alert.AlertType.WARNING, Texts.get("conflict.title"),
                Texts.get("conflict.header." + kind, name, flag), Texts.get("conflict.text." + kind, list), choices);
        return answer.isPresent() ? Optional.of(ANSWERS.get(answer.getAsInt())) : Optional.empty();
    }
}
