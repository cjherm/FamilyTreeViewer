package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.model.ChroniclePreferences;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.FamilyLinks;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.RelativeActions;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.ConflictDialog;
import cjherm.familytreeviewer.ui.person.PersonEditDialog;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Editing a person: edit dialog → a question per new conflict → copy the new media → one undo step with the
 * person, the new media and the portrait → new images open for tagging. The decisions are in
 * {@link PersonEditing}. Adding a person works the same way (the new person is in the tree while the dialog is open
 * and disappears on cancel); deleting asks first.
 */
final class EditFlow implements RelativeActions {

    /** Keys of the draft that say which dialog it belongs to (the dialog's own keys have no "context."). */
    private static final String MODE = "context.mode";
    private static final String PERSON = "context.person";
    private static final String RELATIVE = "context.relative";
    private static final String RELATION = "context.relation";
    private static final String FAMILY = "context.family";

    private final Stage stage;
    private final ChronicleDocument file;
    private final FamilyTree tree;
    private final MediaActions images;
    private final Consumer<Person> afterChange;

    /** @param afterChange called with the person after a change */
    EditFlow(Stage stage, ChronicleDocument file, MediaActions images, Consumer<Person> afterChange) {
        this.stage = stage;
        this.file = file;
        this.tree = file.getTree();
        this.images = images;
        this.afterChange = afterChange;
    }

    void edit(Person person) {
        edit(person, null);
    }

    /** @param draft inputs to restore (after a crash), or {@code null} */
    private void edit(Person person, Map<String, String> draft) {
        int imageCount = images.mediaOf(person).size();
        Log.info("edit", "Edit dialog opened for " + person.getId() + (draft == null ? "" : " with a draft"));
        PersonEditDialog dialog = dialog(person, imageCount);
        saveDrafts(dialog, Map.of(MODE, "edit", PERSON, person.getId()), draft);
        Optional<PersonEditDialog.Result> edited;
        try {
            edited = dialog.showAndWait();
        } finally {
            deleteDraft();
        }
        if (edited.isEmpty()) {
            Log.info("edit", "Edit dialog cancelled");
        }
        edited.ifPresent(result -> apply(person, result));
    }

    /**
     * Saves the dialog's inputs after every change next to the working copy (crash safety, user's wish
     * 2026-12-18); takes over {@code draft} first if given.
     */
    private void saveDrafts(PersonEditDialog dialog, Map<String, String> context, Map<String, String> draft) {
        dialog.setOnDraftChange(values -> {
            Map<String, String> all = new HashMap<>(values);
            all.putAll(context);
            try {
                file.writeDraft(all);
            } catch (IOException e) {
                Log.warn("file", "Inputs of the edit dialog not saved", e);
            }
        });
        if (draft != null) {
            dialog.applyDraft(draft);
        }
    }

    private void deleteDraft() {
        try {
            file.deleteDraft();
        } catch (IOException e) {
            Log.warn("file", "Saved inputs of the edit dialog not deleted", e);
        }
    }

    /**
     * Opens the edit dialog that was open when the program ended, with the inputs made until then. A person that no
     * longer exists, or a relative of a new person, is left out (then the inputs are dropped or added unrelated).
     *
     * @param select shows the person being edited first
     */
    void restoreDraft(Map<String, String> draft, Consumer<Person> select) {
        String mode = draft.getOrDefault(MODE, "");
        if (mode.equals("edit")) {
            Person person = tree.getPerson(draft.getOrDefault(PERSON, ""));
            if (person == null) {
                Log.warn("edit", "Draft of the edit dialog dropped: the person no longer exists");
                deleteDraft();
                return;
            }
            select.accept(person);
            edit(person, draft);
            return;
        }
        if (!mode.equals("add")) {
            deleteDraft();
            return;
        }
        Person relative = tree.getPerson(draft.getOrDefault(RELATIVE, ""));
        FamilyTree.Relation relation = null;
        try {
            relation = FamilyTree.Relation.valueOf(draft.getOrDefault(RELATION, ""));
        } catch (IllegalArgumentException e) {
            relative = null;
        }
        Log.info("edit", "Restoring an unfinished new person" + (relative == null ? "" : " (" + relation + ")"));
        if (relative == null) {
            create(tree.addPerson(), Texts.get("personAdd.newPerson"), Map.of(MODE, "add"), draft);
            return;
        }
        String familyId = draft.getOrDefault(FAMILY, "-");
        Family family = relative.getSpouseFamilies().stream().filter(f -> f.getId().equals(familyId))
                .findFirst().orElse(null);
        select.accept(relative);
        create(tree.addPerson(relative, relation, family), header(relative, relation),
                addContext(relative, relation, family), draft);
    }

    private static String header(Person relative, FamilyTree.Relation relation) {
        return Texts.get("personAdd.header." + relation.name().toLowerCase(Locale.ROOT), PersonFormat.fullName(relative));
    }

    private static Map<String, String> addContext(Person relative, FamilyTree.Relation relation, Family family) {
        return Map.of(MODE, "add", RELATIVE, relative.getId(), RELATION, relation.name(),
                FAMILY, family == null ? "-" : family.getId());
    }

    private PersonEditDialog dialog(Person person, int imageCount) {
        ChroniclePreferences preferences = ChroniclePreferencesFlow.of(tree);
        return new PersonEditDialog(stage, person, imageCount, images.portraitSupport(person),
                preferences.nameDays() ? preferences.calendar() : null, tree.getPersons(),
                PlaceSuggestions.of(tree), AppSettings.isLifeText());
    }

    @Override
    public void addUnrelated() {
        Log.info("edit", "Adding an unrelated person");
        create(tree.addPerson(), Texts.get("personAdd.newPerson"), Map.of(MODE, "add"), null);
    }

    @Override
    public void add(Person relative, FamilyTree.Relation relation) {
        Family family = null;
        if (relation == FamilyTree.Relation.CHILD) {
            Optional<Optional<Family>> chosen = childFamily(relative);
            if (chosen.isEmpty()) {
                Log.info("edit", "Adding a child cancelled at the partnership question");
                return;
            }
            family = chosen.get().orElse(null);
        }
        Log.info("edit", "Adding " + relation + " of " + relative.getId());
        create(tree.addPerson(relative, relation, family), header(relative, relation),
                addContext(relative, relation, family), null);
    }

    /**
     * The partnership a new child belongs to: the only one without asking, otherwise the user chooses (or a child
     * with an unknown other parent).
     *
     * @return empty if cancelled; inside it the family, or empty for a new family with only {@code parent}
     */
    private Optional<Optional<Family>> childFamily(Person parent) {
        List<Family> families = parent.getSpouseFamilies();
        if (families.size() < 2) {
            return Optional.of(families.stream().findFirst());
        }
        String name = PersonFormat.fullName(parent);
        List<Family> options = new ArrayList<>();
        List<Dialogs.Choice> choices = new ArrayList<>();
        Family alone = null;
        for (Family family : families) {
            Person partner = family.getPartnerOf(parent);
            if (partner == null) {
                alone = family;
                continue;
            }
            String partnerName = PersonFormat.fullName(partner);
            options.add(family);
            choices.add(new Dialogs.Choice(Texts.get("personAdd.childWith", partnerName),
                    Texts.get("personAdd.childWithDetail", name, partnerName)));
        }
        options.add(alone);
        choices.add(new Dialogs.Choice(Texts.get("personAdd.childAlone"), Texts.get("personAdd.childAloneDetail")));
        OptionalInt answer = Dialogs.choose(stage, Alert.AlertType.CONFIRMATION, Texts.get("personAdd.title"),
                Texts.get("personAdd.childQuestion", name), Texts.get("personAdd.childQuestionText"), choices);
        return answer.isEmpty() ? Optional.empty() : Optional.of(Optional.ofNullable(options.get(answer.getAsInt())));
    }

    /** Edit dialog for the new person; OK makes it one undo step, anything else removes the person again. */
    private void create(FamilyTree.NewPerson added, String header, Map<String, String> context,
                        Map<String, String> draft) {
        Person person = added.person();
        boolean committed = false;
        try {
            PersonEditDialog dialog = dialog(person, 0);
            dialog.setTitle(Texts.get("personAdd.title"));
            dialog.setHeaderText(header);
            saveDrafts(dialog, context, draft);
            Optional<PersonEditDialog.Result> result;
            try {
                result = dialog.showAndWait();
            } finally {
                deleteDraft();
            }
            if (result.isEmpty()) {
                Log.info("edit", "Adding a person cancelled");
                return;
            }
            List<MediaItem> newImages = images.importFor(person,
                    PersonEditing.filesToImport(result.get().newImages(), result.get().portrait()));
            Consumer<ChronicleData> mediaEdit = PersonEditing.mediaEdit(newImages,
                    result.get().portrait() != null ? MediaActions.portraitEdit(person, result.get().portrait()) : null);
            FamilyLinks links = result.get().links();
            added.commit(result.get().data(), mediaEdit, links);
            committed = true;
            Log.info("edit", "Person " + person.getId() + " added with " + newImages.size() + " media, "
                    + links.created().size() + " new relatives");
            afterChange.accept(person);
            offerToEdit(links.created());
            List<MediaItem> newPictures = newPictures(newImages, result.get());
            if (!newPictures.isEmpty()) {
                images.openAdded(newPictures, person);
            }
        } finally {
            if (!committed) {
                added.cancel();
            }
        }
    }

    /**
     * Persons just created for family links have only a name: offers to enter more now ("Edit now" opens their edit
     * dialogs one after another) or later.
     */
    private void offerToEdit(List<FamilyLinks.Created> created) {
        if (created.isEmpty()) {
            return;
        }
        StringBuilder names = new StringBuilder();
        for (FamilyLinks.Created c : created) {
            names.append("\n• ").append(Texts.get("familyCreated.entry", PersonFormat.fullName(c.person()),
                    Texts.get("familyCreated.role." + c.relation().name().toLowerCase(Locale.ROOT))));
        }
        ButtonType now = Dialogs.button(Texts.get("familyCreated.editNow"), ButtonBar.ButtonData.OK_DONE);
        ButtonType later = Dialogs.button(Texts.get("common.later"), ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType answer = Dialogs.ask(stage, Alert.AlertType.CONFIRMATION, Texts.get("familyCreated.title"),
                Texts.count("familyCreated.header", created.size()),
                Texts.count("familyCreated.text", created.size()) + "\n" + names, now, later);
        Log.info("edit", "New relatives: " + (answer == now ? "edit now" : "later"));
        if (answer == now) {
            for (FamilyLinks.Created c : created) {
                if (tree.getPerson(c.person().getId()) == c.person()) {
                    edit(c.person());
                }
            }
        }
    }

    @Override
    public void delete(Person person) {
        ButtonType delete = Dialogs.dangerButton(Texts.get("personDelete.button"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = Dialogs.cancelButton();
        if (Dialogs.askSafely(stage, Alert.AlertType.WARNING, Texts.get("personDelete.title"),
                Texts.get("personDelete.header", PersonFormat.fullName(person)), Texts.get("personDelete.text"),
                cancel, delete, cancel) != delete) {
            return;
        }
        Person next = FamilyTree.closestRelative(person);
        Log.info("edit", "Deleting " + person.getId());
        tree.deletePerson(person);
        afterChange.accept(next);
    }

    private void apply(Person person, PersonEditDialog.Result result) {
        Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
        Optional<PersonData> data = PersonEditing.resolveConflicts(tree, person, result.data(), removeLinks,
                // "no children/siblings" ticked in the dialog already removes the children/siblings there
                conflict -> result.links().isEmpty() ? ConflictDialog.ask(stage, conflict)
                        : Optional.of(Conflict.Resolution.KEEP_BOTH));
        if (data.isEmpty()) {
            Log.info("edit", "Edit cancelled at a conflict question");
            return; // cancel: change nothing at all
        }
        // media that could not be copied were reported and are left out; the rest of the edit still applies
        List<MediaItem> newImages = images.importFor(person,
                PersonEditing.filesToImport(result.newImages(), result.portrait()));
        Consumer<ChronicleData> imageEdit = PersonEditing.mediaEdit(newImages,
                PersonEditing.portraitChanged(tree, person, result.portrait())
                        ? MediaActions.portraitEdit(person, result.portrait()) : null);
        boolean changed = tree.updatePerson(person, data.get(), removeLinks, imageEdit, result.links());
        Log.info("edit", "Person " + person.getId() + (changed ? " changed" : " unchanged") + ": "
                + newImages.size() + " new media, portrait changed " + (result.portrait() != null)
                + ", conflicts resolved " + removeLinks + ", " + result.links().created().size() + " new relatives");
        if (changed) {
            afterChange.accept(person);
        }
        offerToEdit(result.links().created());
        List<MediaItem> newPictures = newPictures(newImages, result);
        if (!newPictures.isEmpty()) {
            images.openAdded(newPictures, person); // tag the person's spot on the new images
        }
    }

    /**
     * The new images to open for tagging after the dialog; includes an added image the portrait was cut from (taken
     * from the stored data, where it has the person's tag), first, as the person is surely on it.
     */
    private List<MediaItem> newPictures(List<MediaItem> imported, PersonEditDialog.Result result) {
        List<MediaItem> pictures = new ArrayList<>(imported.stream().filter(MediaItem::isImage).toList());
        MediaItem portraitImage = PersonEditing.addedPortraitImage(result.newImages(), result.portrait());
        MediaItem stored = portraitImage == null ? null : tree.getChronicleData().getMediaItem(portraitImage.file());
        if (stored != null) {
            pictures.add(0, stored);
        }
        return pictures;
    }
}
