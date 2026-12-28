package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.ImportComparison;
import cjherm.familytreeviewer.model.ImportSelection;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ProgressDialog;
import cjherm.familytreeviewer.ui.person.ImportConflictDialog;
import cjherm.familytreeviewer.ui.person.PersonListPane;
import cjherm.familytreeviewer.ui.person.PersonSelectionDialog;
import cjherm.familytreeviewer.update.Updater;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/**
 * "Import chronicle": adds the chosen persons of another chronicle or GEDCOM file, with their families and media, to
 * the open one, as one undo step, with the open chronicle's preferences. Persons already here are recognised: only
 * what is missing is added to them, and the user decides about contradictions.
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
        return run(owner, document, chosen.toPath().toAbsolutePath().normalize());
    }

    private static Optional<FamilyTree.Imported> run(Window owner, ChronicleDocument document, Path source) {
        if (document.getFile() != null && sameFile(source, document.getFile())) {
            Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("importChronicle.title"),
                    Texts.get("importChronicle.itself"), Texts.get("importChronicle.itselfText"), ButtonType.OK);
            return Optional.empty();
        }
        ImportSelection selection;
        ChronicleDocument.Import content;
        try (ChronicleDocument.ImportFile file = ProgressDialog.run(owner, Texts.get("importChronicle.title"),
                Texts.get("importChronicle.reading", source.getFileName()), progress -> read(document, source, progress))) {
            selection = file == null ? null : choose(owner, file, document.getTree());
            if (selection != null && selection.isEmpty()) {
                Log.info("file", "Import of a chronicle: nothing to add");
                Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("importChronicle.title"),
                        Texts.get("importChronicle.nothing"), Texts.get("importChronicle.nothingText"), ButtonType.OK);
                return Optional.empty();
            }
            content = selection == null ? null : ProgressDialog.run(owner, Texts.get("importChronicle.title"),
                    Texts.get("importChronicle.copying"),
                    progress -> document.prepareImport(file, selection, progress::cancelled));
        } catch (Exception e) {
            Log.warn("file", "Import of a chronicle failed", e);
            Dialogs.error(owner, e, "importChronicle.title", "importChronicle.failed");
            return Optional.empty();
        }
        if (content == null) {
            Log.info("file", "Import of a chronicle cancelled");
            return Optional.empty();
        }
        FamilyTree.Imported imported = document.getTree().importChronicle(content.name(), selection,
                content.targets());
        Log.info("file", "Imported " + imported.persons() + " persons, completed " + imported.merged() + ", "
                + imported.families() + " families, "
                + imported.media() + " media (" + (selection.data().isEmpty() ? "no chronicle data" : "chronicle")
                + ", media " + document.getTree().getMediaStorage() + "), links left out: " + selection.lostLinks());
        Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("importChronicle.title"),
                Texts.get("importChronicle.done", content.name()),
                ChronicleNameDialog.message(Texts.get("importChronicle.doneText",
                        Texts.count("importChronicle.persons", imported.persons()),
                        Texts.count("importChronicle.families", imported.families()),
                        Texts.count("importChronicle.media", imported.media()))
                        + completed(imported.merged()) + lostLinks(selection)
                        + (selection.linked() ? "" : "\n\n" + Texts.get("importChronicle.notLinked"))
                        + "\n\n" + Texts.get("importChronicle.undoHint")),
                ButtonType.OK);
        return Optional.of(imported);
    }

    private static ChronicleDocument.ImportFile read(ChronicleDocument document, Path source,
                                                     Updater.Progress progress) throws Exception {
        ChronicleDocument.ImportFile file = document.readImport(source);
        if (progress.cancelled()) {
            file.close();
            return null;
        }
        return file;
    }

    /**
     * Asks which persons to import, and what is right where the data contradict; {@code null} if cancelled. Cancelling
     * the second question leads back to the first one.
     */
    private static ImportSelection choose(Window owner, ChronicleDocument.ImportFile file, FamilyTree tree) {
        ImportComparison comparison = file.compare(tree);
        List<Person> persons = PersonListPane.sorted(comparison.other());
        int present = (int) persons.stream().filter(p -> comparison.status(p) == ImportComparison.Status.PRESENT).count();
        Set<String> previous = null;
        while (true) {
            Optional<PersonSelectionDialog.Selection> chosen = PersonSelectionDialog.forImport(owner, persons, previous,
                    comparison::status, now -> summary(comparison.select(now.ids(), Set.of()), persons.size(), present))
                    .showAndWait();
            if (chosen.isEmpty()) {
                return null;
            }
            previous = chosen.get().ids();
            ImportSelection selection = resolve(owner, comparison, previous);
            if (selection != null) {
                return selection;
            }
        }
    }

    private static String summary(ImportSelection selection, int persons, int present) {
        return Texts.get("importChronicle.selected", selection.chosen(), persons - present,
                Texts.count("importChronicle.families", selection.families()),
                Texts.count("importChronicle.media", selection.media()))
                + (present == 0 ? "" : "\n" + Texts.count("importChronicle.present", present))
                + lostLinks(selection);
    }

    /**
     * Asks what is right in the contradictions of the chosen persons; {@code null} if cancelled. Taking two persons for
     * different ones can bring up new contradictions, e.g. the parents of a child, so it asks again then.
     */
    private static ImportSelection resolve(Window owner, ImportComparison first, Set<String> ids) {
        ImportComparison comparison = first;
        Set<String> different = new HashSet<>();
        List<ImportComparison.Difference> asked = new ArrayList<>();
        List<ImportComparison.Resolution> decisions = new ArrayList<>();
        while (true) {
            Map<Person, List<ImportComparison.Difference>> open = new LinkedHashMap<>();
            comparison.undecided(ids).forEach((person, differences) -> {
                List<ImportComparison.Difference> rest = differences.stream()
                        .filter(d -> asked.stream().noneMatch(d::sameAs)).toList();
                if (!rest.isEmpty()) {
                    open.put(person, rest);
                }
            });
            if (open.isEmpty()) {
                return comparison.select(ids, decisions);
            }
            open.values().forEach(asked::addAll);
            Optional<ImportConflictDialog.Decision> decision =
                    new ImportConflictDialog(owner, comparison, open).showAndWait();
            if (decision.isEmpty()) {
                return null;
            }
            decisions.addAll(decision.get().resolutions());
            different.addAll(decision.get().different());
            Log.info("file", "Import conflicts: " + open.size() + " persons, " + decision.get().resolutions().size()
                    + " own values changed, " + decision.get().different().size() + " different persons");
            comparison = first.withNewPersons(different);
        }
    }

    /** How many persons already here got more data, or nothing. */
    private static String completed(int persons) {
        return persons == 0 ? "" : "\n" + Texts.count("importChronicle.completed", persons);
    }

    /** Hint at the links to persons who are not imported, or nothing. */
    private static String lostLinks(ImportSelection selection) {
        return selection.lostLinks() == 0 ? ""
                : "\n\n" + Texts.count("importChronicle.lostLinks", selection.lostLinks());
    }

    private static boolean sameFile(Path a, Path b) {
        try {
            return Files.exists(b) && Files.isSameFile(a, b);
        } catch (Exception e) {
            return a.equals(b.toAbsolutePath().normalize());
        }
    }
}
