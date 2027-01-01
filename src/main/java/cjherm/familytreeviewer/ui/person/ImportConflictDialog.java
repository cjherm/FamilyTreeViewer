package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.ImportComparison;
import cjherm.familytreeviewer.model.ImportComparison.Difference;
import cjherm.familytreeviewer.model.ImportComparison.Resolution;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.beans.binding.Bindings;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Asks before an import what is right for persons who are already here with contradicting data: per value the one of
 * this chronicle (chosen at first), the imported one, one to be entered, or none; or that the two are different
 * persons. One page per person; only the last one has the button "Import".
 */
public final class ImportConflictDialog extends Dialog<ImportConflictDialog.Decision> {

    /**
     * @param resolutions the decisions, except where the own value stays
     * @param different   identifiers (in the other chronicle) of the persons who are not the same as here
     */
    public record Decision(List<Resolution> resolutions, Set<String> different) {
    }

    private final Map<Person, List<ImportConflictRow>> rows = new LinkedHashMap<>();
    /** Per person of the other chronicle: "These are different persons". */
    private final Map<Person, CheckBox> different = new LinkedHashMap<>();
    private final Map<Person, List<Difference>> conflicts;
    private final List<Node> pages = new ArrayList<>();
    private int page;

    /** @param conflicts per person of the other chronicle what contradicts */
    public ImportConflictDialog(Window owner, ImportComparison comparison, Map<Person, List<Difference>> conflicts) {
        this.conflicts = conflicts;
        initOwner(owner);
        setTitle(Texts.get("importChronicle.title"));
        setHeaderText(Texts.get("importConflict.header"));
        Dialogs.bookHeader(this, Help.button("import-conflicts"));
        setResizable(true);

        Label intro = new Label(Texts.get("importConflict.text"));
        intro.setWrapText(true);
        intro.setMaxWidth(740);
        intro.setMinHeight(Label.USE_PREF_SIZE);
        Button allOwn = new Button(Texts.get("importConflict.allOwn"));
        allOwn.setOnAction(e -> rows.values().forEach(l -> l.forEach(ImportConflictRow::chooseOwn)));
        Button allOther = new Button(Texts.get("importConflict.allImported"));
        allOther.setOnAction(e -> rows.values().forEach(l -> l.forEach(ImportConflictRow::chooseImported)));

        conflicts.forEach((person, differences) -> pages.add(page(person, comparison.match(person), differences)));
        int most = conflicts.values().stream().mapToInt(List::size).max().orElse(0);
        Label count = Styles.bold(Texts.get("importConflict.summary", Texts.count("importConflict.count",
                        conflicts.values().stream().mapToInt(List::size).sum()),
                Texts.count("importConflict.persons", conflicts.size())));
        Label position = Styles.label("", Styles.SECONDARY);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportWidth(760);
        scroll.setPrefViewportHeight(Math.min(460, 110 + 86 * most));
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox content = new VBox(12, new HBox(count, space, position), intro, new HBox(8, allOwn, allOther), scroll);
        content.setPadding(new Insets(10));
        getDialogPane().setContent(content);
        ButtonType previous = Dialogs.button(Texts.get("importConflict.previous"), ButtonBar.ButtonData.BACK_PREVIOUS);
        ButtonType next = Dialogs.button(Texts.get("importConflict.next"), ButtonBar.ButtonData.NEXT_FORWARD);
        if (pages.size() > 1) {
            getDialogPane().getButtonTypes().add(previous);
        }
        getDialogPane().getButtonTypes().addAll(next, Dialogs.cancelButton());
        Button nextButton = (Button) getDialogPane().lookupButton(next);
        Button previousButton = (Button) getDialogPane().lookupButton(previous);
        Runnable show = () -> {
            scroll.setContent(pages.get(page));
            scroll.setVvalue(0);
            position.setText(Texts.get("importConflict.position", page + 1, pages.size()));
            nextButton.setText(Texts.get(isLast() ? "importChronicle.import" : "importConflict.next"));
            if (previousButton != null) {
                previousButton.setDisable(page == 0);
            }
        };
        nextButton.addEventFilter(ActionEvent.ACTION, e -> {
            if (!pageIsValid()) {
                e.consume();
            } else if (!isLast()) {
                e.consume(); // the window stays open
                page++;
                show.run();
            }
        });
        if (previousButton != null) {
            previousButton.addEventFilter(ActionEvent.ACTION, e -> {
                e.consume();
                page--;
                show.run();
            });
        }
        show.run();
        setResultConverter(button -> button == next ? decision() : null);
    }

    private boolean isLast() {
        return page == pages.size() - 1;
    }

    /** Whether every value entered on this page can be used; otherwise a red hint below it says why not. */
    private boolean pageIsValid() {
        Person person = List.copyOf(conflicts.keySet()).get(page);
        if (different.get(person).isSelected()) {
            return true;
        }
        List<ImportConflictRow> wrong = rows.get(person).stream().filter(row -> !row.check()).toList();
        if (!wrong.isEmpty()) {
            wrong.get(0).focus();
        }
        return wrong.isEmpty();
    }

    private Decision decision() {
        List<Resolution> resolutions = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        rows.forEach((person, list) -> {
            if (different.get(person).isSelected()) {
                ids.add(person.getId());
            } else {
                list.stream().map(ImportConflictRow::resolution).filter(Objects::nonNull).forEach(resolutions::add);
            }
        });
        return new Decision(resolutions, ids);
    }

    private Node page(Person person, Person mine, List<Difference> differences) {
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(8);
        ColumnConstraints label = new ColumnConstraints(170);
        ColumnConstraints value = new ColumnConstraints();
        value.setPercentWidth(36);
        grid.getColumnConstraints().addAll(label, value, value);
        grid.add(Styles.label(Texts.get("importConflict.own"), Styles.SECONDARY), 1, 0);
        grid.add(Styles.label(Texts.get("importConflict.imported"), Styles.SECONDARY), 2, 0);
        List<ImportConflictRow> list = differences.stream().map(ImportConflictRow::new).toList();
        rows.put(person, list);
        int line = 1;
        for (ImportConflictRow row : list) {
            line = row.addTo(grid, line);
        }
        CheckBox notSame = new CheckBox(Texts.get("importConflict.different"));
        different.put(person, notSame);
        grid.disableProperty().bind(Bindings.createBooleanBinding(notSame::isSelected, notSame.selectedProperty()));
        VBox box = new VBox(10, Styles.bold(PersonFormat.nameWithLifespan(mine)), grid, notSame);
        box.setPadding(new Insets(4, 16, 8, 4));
        return box;
    }
}
