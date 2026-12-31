package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.FamilyLinks;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.SuggestionField;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static cjherm.familytreeviewer.ui.person.EditFields.label;

/**
 * Father, mother, partners, children and siblings in the person edit dialog (user's wish 2026-12-18). Linked persons
 * are listed with ✕ (removes only the link). New entries are typed: the field suggests persons of the chronicle, and
 * only a person picked from the list is linked; a name that was not picked becomes a new person (marked "new").
 * Impossible links are shown in red below the field and block "Apply". Below a partner entered here, engagement,
 * marriage and divorce of the new partnership can be entered right away (user's wish 2026-12-18).
 */
final class FamilyFields {

    private final PlaceSuggestions places;
    private static final int MAX_SUGGESTIONS = 8;

    private final Person person;
    private final Collection<Person> allPersons;
    private final CheckBox noChildren;
    private final CheckBox noSiblings;
    /** The row shown for each linked person. */
    private final Map<Person, HBox> linkedRows = new HashMap<>();
    private final List<Person> children = new ArrayList<>();
    private final List<Person> siblings = new ArrayList<>();
    /** Children or siblings to delete from the chronicle because "no children/siblings" was ticked. */
    private final List<Person> deletes = new ArrayList<>();
    private final List<Person> unlinks = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final VBox fatherBox = new VBox(4);
    private final VBox motherBox = new VBox(4);
    private final VBox partnersBox = new VBox(6);
    private final VBox childrenBox = new VBox(6);
    private final VBox siblingsBox = new VBox(6);
    private Runnable onLinksChanged = () -> { };

    /**
     * @param noChildren "has no children", shown first among the children; ticked, it greys out the children and
     *                   removes them (asking whether to delete each from the chronicle)
     * @param noSiblings the same for siblings
     */
    FamilyFields(Person person, Collection<Person> allPersons, CheckBox noChildren, CheckBox noSiblings, PlaceSuggestions places) {
        this.places = places;
        this.person = person;
        this.allPersons = allPersons;
        this.noChildren = noChildren;
        this.noSiblings = noSiblings;
        noChildren.setOnAction(e -> flagChanged(noChildren, children, childrenBox, FamilyTree.Relation.CHILD));
        noSiblings.setOnAction(e -> flagChanged(noSiblings, siblings, siblingsBox, FamilyTree.Relation.SIBLING));

        showParent(fatherBox, person.getFather(), FamilyTree.Relation.FATHER);
        showParent(motherBox, person.getMother(), FamilyTree.Relation.MOTHER);
        for (Family family : person.getSpouseFamilies()) {
            Person partner = family.getPartnerOf(person);
            if (partner != null) {
                partnersBox.getChildren().add(linked(partner, null, partnersBox));
            }
        }
        for (Family family : person.getSpouseFamilies()) {
            Person partner = family.getPartnerOf(person);
            for (Person child : family.getChildren()) {
                String with = partner == null ? null : Texts.get("familyEdit.withPartner",
                        PersonFormat.fullName(partner));
                childrenBox.getChildren().add(linked(child, with, childrenBox));
                children.add(child);
            }
        }
        for (Person sibling : person.getSiblings()) {
            siblingsBox.getChildren().add(linked(sibling, null, siblingsBox));
            siblings.add(sibling);
        }
    }

    /** Called when a linked person is removed in the dialog, or such a removal is undone. */
    void setOnLinksChanged(Runnable onLinksChanged) {
        this.onLinksChanged = onLinksChanged;
    }

    /** Whether {@code other} stays linked, i.e. was neither removed with ✕ nor marked for deletion. */
    boolean keeps(Person other) {
        return !unlinks.contains(other) && !deletes.contains(other);
    }

    /**
     * "No children/siblings" ticked by the user while children (siblings) are still shown: asks once for all of
     * them (user's wish 2026-12-18). Delete: they leave the dialog and are deleted from the chronicle when applying.
     * Keep: they leave the dialog and only the link goes. Cancel: nothing happens, the flag is unticked again.
     */
    private void flagChanged(CheckBox flag, List<Person> linked, VBox box, FamilyTree.Relation relation) {
        List<Person> shown = flag.isSelected()
                ? linked.stream().filter(p -> box.getChildren().contains(linkedRows.get(p))).toList()
                : List.of();
        if (!shown.isEmpty()) {
            // Delete far left, Keep next to Cancel; Cancel is the default against an accidental Enter (user)
            ButtonType delete = Dialogs.dangerButton(Texts.get("personDelete.button"), ButtonBar.ButtonData.LEFT);
            ButtonType keep = Dialogs.button(Texts.get("familyEdit.keep"), ButtonBar.ButtonData.NO);
            ButtonType cancel = Dialogs.cancelButton();
            String kind = relation == FamilyTree.Relation.CHILD ? "child" : "sibling";
            String names = shown.stream().map(p -> "• " + PersonFormat.fullName(p))
                    .collect(Collectors.joining("\n"));
            ButtonType answer = Dialogs.askSafely(flag.getScene().getWindow(), Alert.AlertType.CONFIRMATION,
                    Texts.get("familyEdit.removeTitle." + kind),
                    Texts.get("familyEdit.removeHeader." + kind, PersonFormat.fullName(person)),
                    Texts.get("familyEdit.removeText." + kind, names, PersonFormat.fullName(person)),
                    cancel, delete, keep, cancel);
            if (answer != delete && answer != keep) {
                flag.setSelected(false);
            } else {
                for (Person other : shown) {
                    box.getChildren().remove(linkedRows.get(other));
                    (answer == delete ? deletes : unlinks).add(other);
                }
            }
        }
        entries.forEach(Entry::check);
        onLinksChanged.run();
    }

    int addTo(GridPane grid, int row) {
        row = addRow(grid, row, Texts.get("personView.father"), fatherBox);
        row = addRow(grid, row, Texts.get("personView.mother"), motherBox);
        row = addRow(grid, row, Texts.get("personView.partner"), withAddButton(partnersBox,
                "familyEdit.addPartner", FamilyTree.Relation.PARTNER));
        row = addRow(grid, row, Texts.get("personView.children"), withFlag(noChildren, withAddButton(childrenBox,
                "familyEdit.addChild", FamilyTree.Relation.CHILD)));
        row = addRow(grid, row, Texts.get("personView.siblings"), withFlag(noSiblings, withAddButton(siblingsBox,
                "familyEdit.addSibling", FamilyTree.Relation.SIBLING)));
        return row;
    }

    /** The flag first, everything below it greyed out while it is ticked. */
    private static VBox withFlag(CheckBox flag, VBox content) {
        content.disableProperty().bind(flag.selectedProperty());
        flag.setTooltip(new Tooltip(Texts.get("personEdit.familyHint")));
        return new VBox(6, flag, content);
    }

    private static int addRow(GridPane grid, int row, String text, VBox content) {
        Label label = label(text);
        GridPane.setValignment(label, VPos.TOP);
        grid.add(label, 0, row);
        grid.add(content, 1, row, 3, 1);
        return row + 1;
    }

    private VBox withAddButton(VBox box, String textKey, FamilyTree.Relation relation) {
        Button add = new Button(Texts.get(textKey));
        add.setOnAction(e -> {
            Entry entry = newEntry(relation, box, true);
            box.getChildren().add(entry.row);
            entry.field.requestFocus();
        });
        return new VBox(6, box, add);
    }

    /** The recorded parent with ✕, or an empty field to enter one. */
    private void showParent(VBox box, Person parent, FamilyTree.Relation relation) {
        if (parent != null) {
            box.getChildren().setAll(linked(parent, null, box));
        } else {
            box.getChildren().setAll(newEntry(relation, box, false).row);
        }
    }

    /** A linked person: name (and "with …") and ✕, which removes the link when applying. */
    private HBox linked(Person other, String suffix, VBox box) {
        Label name = new Label(suffix == null ? PersonFormat.fullName(other)
                : PersonFormat.fullName(other) + " " + suffix);
        Button remove = new Button("✕");
        remove.setTooltip(new Tooltip(Texts.get("familyEdit.unlink")));
        HBox row = new HBox(8, name, remove);
        row.setAlignment(Pos.CENTER_LEFT);
        linkedRows.put(other, row);
        remove.setOnAction(e -> {
            unlinks.add(other);
            box.getChildren().remove(row);
            if (box == fatherBox) {
                showParent(fatherBox, null, FamilyTree.Relation.FATHER);
            } else if (box == motherBox) {
                showParent(motherBox, null, FamilyTree.Relation.MOTHER);
            }
            entries.forEach(Entry::check); // a person unlinked here may be linked differently now
            onLinksChanged.run();
        });
        return row;
    }

    private Entry newEntry(FamilyTree.Relation relation, VBox box, boolean removable) {
        Entry entry = new Entry(relation);
        entries.add(entry);
        if (removable) {
            Button remove = new Button("✕");
            remove.setTooltip(new Tooltip(Texts.get("personEdit.removeEntry")));
            remove.setOnAction(e -> {
                entries.remove(entry);
                box.getChildren().remove(entry.row);
                entries.forEach(Entry::check);
            });
            entry.line.getChildren().add(remove);
        }
        return entry;
    }

    private record State(List<Person> unlinks, List<Person> deletes, List<Entry> entries, List<List<Node>> rows,
                         List<EntryState> values) {
    }

    private record EntryState(String text, Person chosen, Family partnership,
                              PartnershipFields.State newPartnership) {
    }

    /** Snapshot for undo (opaque): removed links, the rows shown (same objects) and the typed entries. */
    Object state() {
        return new State(List.copyOf(unlinks), List.copyOf(deletes), List.copyOf(entries),
                boxes().stream().map(b -> List.copyOf(b.getChildren())).toList(),
                entries.stream().map(e -> new EntryState(e.field.getText(), e.field.getChosen(),
                        e.partnership == null ? null : e.partnership.getValue(),
                        e.newPartnership == null ? null : e.newPartnership.state())).toList());
    }

    void restore(Object snapshot) {
        State state = (State) snapshot;
        unlinks.clear();
        unlinks.addAll(state.unlinks());
        deletes.clear();
        deletes.addAll(state.deletes());
        entries.clear();
        entries.addAll(state.entries());
        List<VBox> boxes = boxes();
        for (int i = 0; i < boxes.size(); i++) {
            boxes.get(i).getChildren().setAll(state.rows().get(i));
        }
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            EntryState value = state.values().get(i);
            entry.field.restore(value.text(), value.chosen());
            if (entry.partnership != null) {
                entry.partnership.setValue(value.partnership());
            }
            if (entry.newPartnership != null) {
                entry.newPartnership.restore(value.newPartnership());
            }
        }
        entries.forEach(Entry::check);
        onLinksChanged.run();
    }

    void saveDraft(EditDraft draft, String key) {
        draft.put(key + ".unlinks", String.join(" ", unlinks.stream().map(Person::getId).toList()));
        draft.put(key + ".deletes", String.join(" ", deletes.stream().map(Person::getId).toList()));
        draft.put(key + ".count", entries.size());
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            String k = key + "." + i;
            draft.put(k + ".relation", entry.relation.name());
            draft.put(k + ".text", entry.field.getText());
            draft.put(k + ".person", entry.field.getChosen() == null ? null : entry.field.getChosen().getId());
            if (entry.partnership != null) {
                Family family = entry.partnership.getValue();
                draft.put(k + ".family", family == null ? "-" : family.getId());
            }
            if (entry.newPartnership != null) {
                entry.newPartnership.saveDraft(draft, k + ".partnership");
            }
        }
    }

    /**
     * Takes over saved inputs (on a dialog just opened): removed links and persons, then the typed entries.
     * Persons that no longer exist are left out.
     */
    void loadDraft(EditDraft draft, String key) {
        for (String id : ids(draft.text(key + ".deletes"))) {
            byId(id).filter(p -> !deletes.contains(p) && linkedRows.containsKey(p)).ifPresent(p -> {
                boxes().forEach(b -> b.getChildren().remove(linkedRows.get(p)));
                deletes.add(p);
            });
        }
        for (String id : ids(draft.text(key + ".unlinks"))) {
            byId(id).filter(p -> !unlinks.contains(p) && linkedRows.containsKey(p)).ifPresent(p -> {
                for (VBox box : boxes()) {
                    if (box.getChildren().remove(linkedRows.get(p))) {
                        if (box == fatherBox) {
                            showParent(fatherBox, null, FamilyTree.Relation.FATHER);
                        } else if (box == motherBox) {
                            showParent(motherBox, null, FamilyTree.Relation.MOTHER);
                        }
                    }
                }
                unlinks.add(p);
            });
        }
        for (int i = 0; i < draft.count(key + ".count"); i++) {
            String k = key + "." + i;
            FamilyTree.Relation relation;
            try {
                relation = FamilyTree.Relation.valueOf(draft.text(k + ".relation"));
            } catch (IllegalArgumentException e) {
                continue;
            }
            Person chosen = byId(draft.text(k + ".person")).orElse(null);
            Entry entry = switch (relation) {
                case FATHER, MOTHER -> entries.stream().filter(e -> e.relation == relation).findFirst().orElse(null);
                case PARTNER -> addEntry(relation, partnersBox);
                case CHILD -> addEntry(relation, childrenBox);
                case SIBLING -> addEntry(relation, siblingsBox);
            };
            if (entry == null) {
                continue; // the parent is linked (again)
            }
            entry.field.restore(draft.text(k + ".text"), chosen);
            String familyId = draft.get(k + ".family");
            if (entry.partnership != null && familyId != null) {
                entry.partnership.getItems().stream()
                        .filter(f -> f == null ? familyId.equals("-") : f.getId().equals(familyId))
                        .findFirst().ifPresent(entry.partnership::setValue);
            }
            if (entry.newPartnership != null) {
                entry.newPartnership.loadDraft(draft, k + ".partnership");
            }
            entry.check();
        }
        entries.forEach(Entry::check);
        onLinksChanged.run();
    }

    private Entry addEntry(FamilyTree.Relation relation, VBox box) {
        Entry entry = newEntry(relation, box, true);
        box.getChildren().add(entry.row);
        return entry;
    }

    private static List<String> ids(String text) {
        return text.isBlank() ? List.of() : List.of(text.trim().split(" "));
    }

    private Optional<Person> byId(String id) {
        return allPersons.stream().filter(p -> p.getId().equals(id)).findFirst();
    }

    private List<VBox> boxes() {
        return List.of(fatherBox, motherBox, partnersBox, childrenBox, siblingsBox);
    }

    /** The changes to apply; call {@link #check()} first. */
    FamilyLinks links() {
        FamilyLinks links = new FamilyLinks();
        deletes.forEach(links::delete);
        unlinks.forEach(links::unlink);
        for (Entry entry : entries) {
            if (entry.ignored()) {
                continue;
            }
            Family family = entry.partnership == null ? null : entry.partnership.getValue();
            if (entry.newPartnership != null) {
                PersonData.Partnership dates = entry.newPartnership.hasInput() ? entry.newPartnership.value() : null;
                if (entry.field.getChosen() != null) {
                    links.linkPartner(entry.field.getChosen(), dates);
                } else if (!entry.field.getText().isBlank()) {
                    links.linkNewPartner(entry.field.getText(), dates);
                }
            } else if (entry.field.getChosen() != null) {
                links.link(entry.relation, entry.field.getChosen(), family);
            } else if (!entry.field.getText().isBlank()) {
                links.linkNew(entry.relation, entry.field.getText(), family);
            }
        }
        return links;
    }

    /** Checks every entry; focuses the first one with a problem. @return {@code true} if all can be applied */
    boolean check() {
        entries.forEach(Entry::check);
        Optional<Entry> wrong = entries.stream().filter(e -> e.problem.isVisible()).findFirst();
        wrong.ifPresent(e -> e.field.requestFocus());
        return wrong.isEmpty();
    }

    /** One typed entry: "NEW" badge, field, for children the partnership, the problem in red. */
    private final class Entry {
        private final FamilyTree.Relation relation;
        private final SuggestionField<Person> field;
        private final Label newMark = Styles.style(new Label(Texts.get("familyEdit.new")), "new-badge");
        private final Label sameName = Styles.hint(Texts.get("familyEdit.newSameName"));
        private final ChoiceBox<Family> partnership;
        /** Partners: engagement, marriage and divorce of the new partnership, shown once a name is entered. */
        private final PartnershipFields newPartnership;
        private final Label partnershipTitle = Styles.bold("");
        private final VBox partnershipBox;
        private final Label problem = Styles.label("", Styles.CONFLICT_TEXT);
        private final HBox line;
        private final VBox row;

        Entry(FamilyTree.Relation relation) {
            this.relation = relation;
            field = new SuggestionField<>(this::suggestions, PersonFormat::listEntry, PersonFormat::fullName);
            field.setPromptText(Texts.get("familyEdit.prompt"));
            field.setPrefColumnCount(20);
            newMark.setTooltip(new Tooltip(Texts.get("familyEdit.newTooltip")));
            partnership = relation == FamilyTree.Relation.CHILD ? partnershipChoice() : null;
            line = new HBox(8, newMark, field, sameName);
            if (partnership != null) {
                line.getChildren().add(partnership);
            }
            line.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(field, Priority.ALWAYS);
            problem.setWrapText(true);
            row = new VBox(2, line, problem);
            if (relation == FamilyTree.Relation.PARTNER) {
                newPartnership = new PartnershipFields(places);
                GridPane dates = new GridPane();
                dates.setHgap(12);
                dates.setVgap(10);
                ColumnConstraints grow = new ColumnConstraints();
                grow.setHgrow(Priority.ALWAYS);
                ColumnConstraints grow2 = new ColumnConstraints();
                grow2.setHgrow(Priority.ALWAYS);
                dates.getColumnConstraints().addAll(new ColumnConstraints(90), grow, grow2, new ColumnConstraints());
                newPartnership.addEventsTo(dates, 0);
                partnershipBox = new VBox(6, partnershipTitle, dates);
                partnershipBox.setPadding(new Insets(6, 0, 4, 0));
                row.getChildren().add(partnershipBox);
            } else {
                newPartnership = null;
                partnershipBox = null;
            }
            field.textProperty().addListener((obs, old, text) -> check());
            field.chosenProperty().addListener((obs, old, chosen) -> {
                check();
                entries.stream().filter(e -> e != this).forEach(Entry::check); // duplicates
            });
            check();
        }

        private List<Person> suggestions(String text) {
            if (text == null || text.isBlank()) {
                return List.of();
            }
            return allPersons.stream()
                    .filter(p -> p != person && !deletes.contains(p) && PersonFormat.matches(p, text))
                    .filter(p -> FamilyTree.fitsAs(person, relation, p)) // father: a man born earlier, …
                    .limit(MAX_SUGGESTIONS)
                    .toList();
        }

        /** Children: which partnership, or another (unknown) parent; only when there is a partner. */
        private ChoiceBox<Family> partnershipChoice() {
            List<Family> withPartner = person.getSpouseFamilies().stream()
                    .filter(f -> f.getPartnerOf(person) != null).toList();
            if (withPartner.isEmpty()) {
                return null;
            }
            ChoiceBox<Family> choice = new ChoiceBox<>();
            choice.getItems().addAll(withPartner);
            choice.getItems().add(null);
            choice.setConverter(new StringConverter<>() {
                @Override
                public String toString(Family family) {
                    return family == null ? Texts.get("familyEdit.otherParent")
                            : Texts.get("familyEdit.withPartner", PersonFormat.fullName(family.getPartnerOf(person)));
                }

                @Override
                public Family fromString(String string) {
                    return null;
                }
            });
            choice.setValue(withPartner.get(0));
            return choice;
        }

        /** In a section greyed out by "no children/siblings": not applied and not checked. */
        boolean ignored() {
            return relation == FamilyTree.Relation.CHILD && noChildren.isSelected()
                    || relation == FamilyTree.Relation.SIBLING && noSiblings.isSelected();
        }

        void check() {
            Person chosen = field.getChosen();
            boolean typed = chosen == null && !field.getText().isBlank();
            newMark.setVisible(typed); // keeps its place, so the field does not jump
            boolean same = typed && sameNameExists();
            sameName.setVisible(same);
            sameName.setManaged(same);
            String text = chosen == null || ignored() ? null : problemText(chosen);
            problem.setText(text == null ? "" : text);
            problem.setVisible(text != null);
            problem.setManaged(text != null);
            if (partnershipBox != null) {
                // shown once a partner is named; kept while dates are entered, so nothing typed gets hidden
                String name = chosen != null ? PersonFormat.fullName(chosen) : field.getText().trim();
                boolean show = !name.isEmpty() || newPartnership.hasInput();
                partnershipBox.setVisible(show);
                partnershipBox.setManaged(show);
                partnershipTitle.setText(name.isEmpty() ? Texts.get("personEdit.partnershipUnknown")
                        : Texts.get("personEdit.partnershipWith", name));
            }
        }

        private boolean sameNameExists() {
            String typed = field.getText().trim().toLowerCase(Locale.ROOT);
            return allPersons.stream().anyMatch(p -> PersonFormat.fullName(p).toLowerCase(Locale.ROOT).equals(typed));
        }

        private String problemText(Person chosen) {
            String name = PersonFormat.fullName(chosen);
            boolean duplicate = entries.stream().anyMatch(e -> e != this && e.field.getChosen() == chosen);
            if (duplicate) {
                return Texts.get("familyEdit.problem.duplicate", name);
            }
            Optional<FamilyTree.LinkProblem> found = FamilyTree.linkProblem(person, relation, chosen);
            if (found.isEmpty()
                    || found.get() == FamilyTree.LinkProblem.ALREADY_RELATED && unlinks.contains(chosen)) {
                return null;
            }
            return switch (found.get()) {
                case SELF -> Texts.get("familyEdit.problem.self");
                case ALREADY_RELATED -> Texts.get("familyEdit.problem.related", name);
                case HAS_PARENTS -> relation == FamilyTree.Relation.CHILD
                        ? Texts.get("familyEdit.problem.hasParents.child", name)
                        : Texts.get("familyEdit.problem.hasParents.sibling", name);
                case ANCESTOR -> Texts.get("familyEdit.problem.ancestor", name);
                case DESCENDANT -> Texts.get("familyEdit.problem.descendant", name);
            };
        }
    }
}
