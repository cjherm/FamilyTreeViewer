package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaListTest {

    private static FamilyTree treeWith(List<MediaItem> items) throws Exception {
        FamilyTree tree = TestData.sampleTree();
        items.forEach(tree.getChronicleData()::addMediaItem);
        return tree;
    }

    private static final EditDescription.Media TITLE = EditDescription.Media.of(EditDescription.MediaChange.TITLE,
            MediaType.IMAGE);

    private static final MediaItem A = new MediaItem("media/a.jpg", "A", List.of());
    private static final MediaItem B = new MediaItem("media/b.jpg", "B", List.of());
    private static final MediaItem C = new MediaItem("media/c.jpg", "C", List.of());

    @Test
    void pagesWithinTheList() throws Exception {
        MediaList list = new MediaList(treeWith(List.of(A, B, C)), List.of(A, B, C), 7);

        assertEquals(2, list.index());
        assertFalse(list.hasNext());
        assertTrue(list.hasPrevious());
        list.moveTo(-3);
        assertEquals(A, list.current());
        assertFalse(list.hasPrevious());
    }

    @Test
    void removingShowsTheNextOneWithItsOwnTitle() throws Exception {
        FamilyTree tree = treeWith(List.of(A, B, C));
        MediaList list = new MediaList(tree, List.of(A, B, C), 1);

        assertTrue(list.removeCurrent());

        assertEquals(C, list.current());
        assertEquals(2, list.size());
        assertNull(tree.getChronicleData().getMediaItem(B.file()));
        // the title field still says "B": that must count as a change only when compared with B, not with C
        assertTrue(list.titleDiffers("B"));
        assertFalse(list.titleDiffers(" C "));
    }

    @Test
    void removingTheLastShowsThePreviousOneAndThenNothing() throws Exception {
        MediaList list = new MediaList(treeWith(List.of(A, B)), List.of(A, B), 1);

        list.removeCurrent();
        assertEquals(A, list.current());
        list.removeCurrent();
        assertTrue(list.isEmpty());
        assertNull(list.current());
        assertFalse(list.titleDiffers("anything"));
    }

    @Test
    void showsTheCurrentStateAfterUndo() throws Exception {
        FamilyTree tree = treeWith(List.of(A));
        MediaList list = new MediaList(tree, List.of(A), 0);

        assertTrue(list.replace(TITLE, A.withTitle("New")));
        assertEquals("New", list.current().title());
        assertFalse(list.replace(TITLE, A.withTitle("New")));
        tree.undo();
        assertEquals("A", list.current().title());
    }
}
