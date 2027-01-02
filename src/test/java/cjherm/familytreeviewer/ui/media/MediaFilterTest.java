package cjherm.familytreeviewer.ui.media;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaDetails;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The search on the media page. */
class MediaFilterTest {

    private final FamilyTree tree = TestData.sampleTree();
    private final MediaItem item = new MediaItem("Media/Photos/IMG_0815.jpg", "Sommerfest",
            List.of(MediaTag.withoutPosition("@I1@")))
            .withDetails(new MediaDetails("12 JUN 1946", "Łódź, Polen", "Großvater singt.\nIm Garten."));

    private boolean finds(String query) {
        return new MediaFilter(tree, query).matches(item);
    }

    @Test
    void findsEveryKindOfText() {
        for (String query : List.of("sommer", "IMG_0815", "12.06.1946", "1946", "lodz", "Łódź", "garten",
                tree.getPerson("@I1@").getSurname(), tree.getPerson("@I1@").getGivenName(), "", "  ")) {
            assertTrue(finds(query), query);
        }
        assertFalse(finds("Winter"));
        assertFalse(finds("Photos"), "the folder is no text about the medium");
    }

    @Test
    void allWordsMustOccur() {
        assertTrue(finds("1946 garten sommerfest"));
        assertFalse(finds("1947 garten"));
    }

    @Test
    void aMediumWithoutDetailsIsFoundByItsFileName() {
        assertTrue(new MediaFilter(tree, "scan").matches(new MediaItem("D:\\Alt\\Scan 7.png", null, List.of())));
    }
}
