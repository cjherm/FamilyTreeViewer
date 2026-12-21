package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.ui.person.PersonEditDialog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonEditingTest {

    private FamilyTree tree;
    private Person karl;

    @BeforeEach
    void load() throws Exception {
        tree = TestData.sampleTree();
        karl = tree.getPerson("@I3@"); // has two children and a sister
    }

    private Optional<PersonData> resolve(PersonData data, Set<Conflict.Type> removeLinks,
                                         Conflict.Resolution answer) {
        return PersonEditing.resolveConflicts(tree, karl, data, removeLinks, c -> Optional.ofNullable(answer));
    }

    @Test
    void flagIsRightRemovesTheLinksAndKeepsTheFlag() {
        Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
        PersonData data = PersonData.of(karl).withNoChildren(true);
        assertEquals(Optional.of(data), resolve(data, removeLinks, Conflict.Resolution.FLAG_IS_RIGHT));
        assertEquals(Set.of(Conflict.Type.NO_CHILDREN), removeLinks);
    }

    @Test
    void entriesAreRightDropTheFlag() {
        Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
        PersonData data = PersonData.of(karl).withNoChildren(true).withNoSiblings(true);
        PersonData resolved = resolve(data, removeLinks, Conflict.Resolution.ENTRIES_ARE_RIGHT).orElseThrow();
        assertFalse(resolved.noChildren());
        assertFalse(resolved.noSiblings());
        assertTrue(removeLinks.isEmpty());
    }

    @Test
    void keepBothChangesNothingAndCancelStopsEverything() {
        Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
        PersonData data = PersonData.of(karl).withNoSiblings(true);
        assertEquals(Optional.of(data), resolve(data, removeLinks, Conflict.Resolution.KEEP_BOTH));
        assertTrue(removeLinks.isEmpty());
        assertEquals(Optional.empty(), resolve(data, removeLinks, null));
    }

    @Test
    void everyNewConflictIsAskedOnce() {
        List<Conflict.Type> asked = new ArrayList<>();
        PersonEditing.resolveConflicts(tree, karl, PersonData.of(karl).withNoChildren(true).withNoSiblings(true),
                EnumSet.noneOf(Conflict.Type.class), c -> {
                    asked.add(c.type());
                    return Optional.of(Conflict.Resolution.KEEP_BOTH);
                });
        assertEquals(List.of(Conflict.Type.NO_CHILDREN, Conflict.Type.NO_SIBLINGS), asked);
    }

    @Test
    void portraitChangesOnlyWhenItDiffersOrComesFromDisk() {
        MediaItem image = new MediaItem("media/a.jpg", null, List.of());
        Portrait portrait = new Portrait(karl.getId(), image.file(), 0.5, 0.5, 0.5);
        tree.editMedia(EditDescription.Media.added(1), d -> {
            d.addMediaItem(image);
            d.setPortrait(portrait);
        });
        assertFalse(PersonEditing.portraitChanged(tree, karl, null));
        assertFalse(PersonEditing.portraitChanged(tree, karl, new PersonEditDialog.PortraitChange(portrait, null)));
        assertTrue(PersonEditing.portraitChanged(tree, karl, new PersonEditDialog.PortraitChange(null, null)));
        assertTrue(PersonEditing.portraitChanged(tree, karl,
                new PersonEditDialog.PortraitChange(new Portrait(karl.getId(), image.file(), 0.4, 0.5, 0.5), null)));
        assertTrue(PersonEditing.portraitChanged(tree, karl, new PersonEditDialog.PortraitChange(portrait, image)));
    }

    @Test
    void anAddedImageUsedForThePortraitIsNotCopiedTwice() {
        java.io.File oma = new java.io.File("C:/Fotos/Oma.jpg");
        java.io.File feier = new java.io.File("C:/Fotos/Feier.mp4");
        MediaItem copied = new MediaItem("Media/Photos/Oma.jpg", "Oma", List.of());
        Portrait portrait = new Portrait(karl.getId(), copied.file(), 0.5, 0.5, 0.3);
        List<java.io.File> added = List.of(oma, feier);

        PersonEditDialog.PortraitChange fromAdded = new PersonEditDialog.PortraitChange(portrait, copied, oma);
        assertEquals(List.of(feier), PersonEditing.filesToImport(added, fromAdded));
        assertEquals(copied, PersonEditing.addedPortraitImage(added, fromAdded));

        // a photo from disk that was not added in the dialog, an existing image, no portrait change
        PersonEditDialog.PortraitChange fromDisk = new PersonEditDialog.PortraitChange(portrait, copied,
                new java.io.File("C:/Fotos/Anders.jpg"));
        for (PersonEditDialog.PortraitChange other : java.util.Arrays.asList(fromDisk,
                new PersonEditDialog.PortraitChange(portrait, null), null)) {
            assertEquals(added, PersonEditing.filesToImport(added, other));
            assertNull(PersonEditing.addedPortraitImage(added, other));
        }
    }

    @Test
    void mediaEditAddsNewMediaBeforeThePortrait() {
        assertNull(PersonEditing.mediaEdit(List.of(), null));
        MediaItem image = new MediaItem("media/b.jpg", null, List.of());
        List<String> order = new ArrayList<>();
        Consumer<ChronicleData> portraitEdit =
                d -> order.add(d.getMediaItem("media/b.jpg") != null ? "portrait after add" : "too early");
        ChronicleData data = new ChronicleData();
        PersonEditing.mediaEdit(List.of(image), portraitEdit).accept(data);
        assertEquals(List.of("portrait after add"), order);
        assertEquals(List.of(image), data.getMediaItems());
    }
}
