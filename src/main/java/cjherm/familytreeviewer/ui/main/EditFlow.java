package cjherm.familytreeviewer.ui.main;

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

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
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

    private final Stage stage;
    private final FamilyTree tree;
    private final MediaActions images;
    private final Consumer<Person> afterChange;

    /** @param afterChange called with the person after a change */
    EditFlow(Stage stage, FamilyTree tree, MediaActions images, Consumer<Person> afterChange) {
        this.stage = stage;
        this.tree = tree;
        this.images = images;
        this.afterChange = afterChange;
    }

    void edit(Person person) {
        int imageCount = images.mediaOf(person).size();
        Log.info("edit", "Edit dialog opened for " + person.getId());
        Optional<PersonEditDialog.Result> edited = dialog(person, imageCount).showAndWait();
        if (edited.isEmpty()) {
            Log.info("edit", "Edit dialog cancelled");
        }
        edited.ifPresent(result -> apply(person, result));
    }

    private PersonEditDialog dialog(Person person, int imageCount) {
        return new PersonEditDialog(stage, person, imageCount, images.portraitSupport(person),
                AppSettings.isNameDaysEnabled() ? AppSettings.getNameDayCalendar() : null, tree.getPersons());
    }

    @Override
    public void addUnrelated() {
        Log.info("edit", "Adding an unrelated person");
        create(tree.addPerson(), Texts.get("personAdd.newPerson"));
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
        create(tree.addPerson(relative, relation, family), Texts.get("personAdd.header."
                + relation.name().toLowerCase(Locale.ROOT), PersonFormat.fullName(relative)));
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
    private void create(FamilyTree.NewPerson added, String header) {
        Person person = added.person();
        boolean committed = false;
        try {
            PersonEditDialog dialog = dialog(person, 0);
            dialog.setTitle(Texts.get("personAdd.title"));
            dialog.setHeaderText(header);
            Optional<PersonEditDialog.Result> result = dialog.showAndWait();
            if (result.isEmpty()) {
                Log.info("edit", "Adding a person cancelled");
                return;
            }
            List<MediaItem> newImages = images.importFor(person, result.get().newImages());
            Consumer<ChronicleData> mediaEdit = PersonEditing.mediaEdit(newImages,
                    result.get().portrait() != null ? MediaActions.portraitEdit(person, result.get().portrait()) : null);
            FamilyLinks links = result.get().links();
            added.commit(result.get().data(), mediaEdit, links);
            committed = true;
            Log.info("edit", "Person " + person.getId() + " added with " + newImages.size() + " media, "
                    + links.created().size() + " new relatives");
            afterChange.accept(person);
            offerToEdit(links.created());
            List<MediaItem> newPictures = newImages.stream().filter(MediaItem::isImage).toList();
            if (!newPictures.isEmpty()) {
                images.open(newPictures, 0);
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
        ButtonType delete = Dialogs.button(Texts.get("personDelete.button"), ButtonBar.ButtonData.OK_DONE);
        if (Dialogs.ask(stage, Alert.AlertType.WARNING, Texts.get("personDelete.title"),
                Texts.get("personDelete.header", PersonFormat.fullName(person)), Texts.get("personDelete.text"),
                delete, Dialogs.cancelButton()) != delete) {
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
        List<MediaItem> newImages = images.importFor(person, result.newImages());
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
        List<MediaItem> newPictures = newImages.stream().filter(MediaItem::isImage).toList();
        if (!newPictures.isEmpty()) {
            images.open(newPictures, 0); // tag the person's spot on the new images
        }
    }
}
