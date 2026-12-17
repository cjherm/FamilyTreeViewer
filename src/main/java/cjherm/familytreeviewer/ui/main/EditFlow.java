package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.ConflictDialog;
import cjherm.familytreeviewer.ui.person.PersonEditDialog;
import javafx.stage.Stage;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Editing a person: edit dialog → a question per new conflict → copy the new media → one undo step with the
 * person, the new media and the portrait → new images open for tagging. The decisions are in
 * {@link PersonEditing}.
 */
final class EditFlow {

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
        Optional<PersonEditDialog.Result> edited =
                new PersonEditDialog(stage, person, imageCount, images.portraitSupport(person),
                        AppSettings.isNameDaysEnabled() ? AppSettings.getNameDayCalendar() : null).showAndWait();
        if (edited.isEmpty()) {
            Log.info("edit", "Edit dialog cancelled");
        }
        edited.ifPresent(result -> apply(person, result));
    }

    private void apply(Person person, PersonEditDialog.Result result) {
        Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
        Optional<PersonData> data = PersonEditing.resolveConflicts(tree, person, result.data(), removeLinks,
                conflict -> ConflictDialog.ask(stage, conflict));
        if (data.isEmpty()) {
            Log.info("edit", "Edit cancelled at a conflict question");
            return; // cancel: change nothing at all
        }
        Optional<List<MediaItem>> imported = images.importFor(person, result.newImages());
        if (imported.isEmpty()) {
            return; // error while copying the media: change nothing
        }
        List<MediaItem> newImages = imported.get();
        Consumer<ChronicleData> imageEdit = PersonEditing.mediaEdit(newImages,
                PersonEditing.portraitChanged(tree, person, result.portrait())
                        ? MediaActions.portraitEdit(person, result.portrait()) : null);
        boolean changed = tree.updatePerson(person, data.get(), removeLinks, imageEdit);
        Log.info("edit", "Person " + person.getId() + (changed ? " changed" : " unchanged") + ": "
                + newImages.size() + " new media, portrait changed " + (result.portrait() != null)
                + ", conflicts resolved " + removeLinks);
        if (changed) {
            afterChange.accept(person);
        }
        List<MediaItem> newPictures = newImages.stream().filter(MediaItem::isImage).toList();
        if (!newPictures.isEmpty()) {
            images.open(newPictures, 0); // tag the person's spot on the new images
        }
    }
}
