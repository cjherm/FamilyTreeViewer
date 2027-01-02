package cjherm.familytreeviewer.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cjherm.familytreeviewer.TestData;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Where the places of media are on the map. */
class MediaPlacesTest {

    private static final Coordinates LIMA = new Coordinates(-12.04637, -77.04279);

    private final FamilyTree tree = TestData.sampleTree();

    private MediaDetails details(String file) {
        return tree.getChronicleData().getMediaItem(file).details();
    }

    @Test
    void coordinatesFoundAreKeptAsOneUndoStep() {
        tree.editMedia(EditDescription.Media.added(2), d -> {
            d.addMediaItem(new MediaItem("a.jpg", null, List.of()).withDetails(new MediaDetails("1946", "Lima", null)));
            d.addMediaItem(new MediaItem("b.jpg", null, List.of()).withDetails(new MediaDetails(null, "Lima, Ohio", null)));
        });
        assertTrue(tree.setPlaceCoordinates(Map.of("Lima", LIMA)));
        assertEquals(new MediaDetails("1946", "Lima", null, LIMA), details("a.jpg"));
        assertNull(details("b.jpg").point(), "another place");
        assertFalse(tree.setPlaceCoordinates(Map.of("Lima", LIMA)), "nothing left to do");
        tree.undo();
        assertNull(details("a.jpg").point());
        tree.redo();
        assertEquals(LIMA, details("a.jpg").point());
    }

    @Test
    void aChangedPlaceLosesItsCoordinates() {
        MediaDetails details = new MediaDetails(null, "Lima", null, LIMA);
        assertEquals(LIMA, details.changedTo("1950", " Lima ", "Text").point());
        assertNull(details.changedTo(null, "Lima, Peru", null).point());
        assertNull(details.changedTo(null, null, null).point());
    }
}
