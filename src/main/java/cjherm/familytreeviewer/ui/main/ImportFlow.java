package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ProgressDialog;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/**
 * "Import chronicle": adds the persons, families and media of another chronicle or GEDCOM file to the open one, as
 * one undo step, with the open chronicle's preferences.
 */
final class ImportFlow {

    private ImportFlow() {
    }

    /**
     * Lets the user choose the file and imports it.
     *
     * @return the import's result, empty if nothing was imported
     */
    static Optional<FamilyTree.Imported> run(Window owner, ChronicleDocument document) {
        File chosen = ChronicleFileChooser.showImportDialog(owner, ChronicleNameDialog.baseFolder());
        if (chosen == null) {
            return Optional.empty();
        }
        Path source = chosen.toPath().toAbsolutePath().normalize();
        if (document.getFile() != null && sameFile(source, document.getFile())) {
            Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("importChronicle.title"),
                    Texts.get("importChronicle.itself"), Texts.get("importChronicle.itselfText"), ButtonType.OK);
            return Optional.empty();
        }
        ChronicleDocument.Import content;
        try {
            content = ProgressDialog.run(owner, Texts.get("importChronicle.title"),
                    Texts.get("importChronicle.reading", source.getFileName()),
                    progress -> document.readImport(source, progress::cancelled));
        } catch (Exception e) {
            Log.warn("file", "Import of a chronicle failed", e);
            Dialogs.error(owner, e, "importChronicle.title", "importChronicle.failed");
            return Optional.empty();
        }
        if (content == null) {
            Log.info("file", "Import of a chronicle cancelled");
            return Optional.empty();
        }
        FamilyTree.Imported imported = document.getTree().importChronicle(content.name(), content.records(),
                content.data(), content.targets());
        Log.info("file", "Imported " + imported.persons() + " persons, " + imported.families() + " families, "
                + imported.media() + " media (" + (content.data().isEmpty() ? "no chronicle data" : "chronicle")
                + ", media " + document.getTree().getMediaStorage() + ")");
        Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("importChronicle.title"),
                Texts.get("importChronicle.done", content.name()),
                ChronicleNameDialog.message(Texts.get("importChronicle.doneText",
                        Texts.count("importChronicle.persons", imported.persons()),
                        Texts.count("importChronicle.families", imported.families()),
                        Texts.count("importChronicle.media", imported.media()))),
                ButtonType.OK);
        return Optional.of(imported);
    }

    private static boolean sameFile(Path a, Path b) {
        try {
            return Files.exists(b) && Files.isSameFile(a, b);
        } catch (Exception e) {
            return a.equals(b.toAbsolutePath().normalize());
        }
    }
}
