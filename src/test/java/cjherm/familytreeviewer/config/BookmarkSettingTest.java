package cjherm.familytreeviewer.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bookmark and "Open the last chronicle automatically" belong together. */
class BookmarkSettingTest {

    private static final AppSettings.Bookmark FIRST =
            new AppSettings.Bookmark(new File("a.chronik").getAbsoluteFile(), "@I1@");

    @AfterEach
    void removeBookmark() {
        AppSettings.setBookmark(null);
    }

    @Test
    void settingAndRemovingSwitchesTheOpeningAtStart() {
        AppSettings.setBookmark(FIRST);
        assertEquals(FIRST, AppSettings.getBookmark());
        assertTrue(AppSettings.isOpenLastFileOnStartup());
        AppSettings.setBookmark(null);
        assertNull(AppSettings.getBookmark());
        assertFalse(AppSettings.isOpenLastFileOnStartup());
    }

    @Test
    void thereIsOnlyOneBookmark() {
        AppSettings.setBookmark(FIRST);
        AppSettings.Bookmark second = new AppSettings.Bookmark(new File("b.chronik").getAbsoluteFile(), "@I2@");
        AppSettings.setBookmark(second);
        assertEquals(second, AppSettings.getBookmark());
    }

    @Test
    void onlySwitchingTheOpeningOffRemovesTheBookmark() {
        AppSettings.setBookmark(FIRST);
        AppSettings.setOpenLastFileOnStartup(true);
        assertEquals(FIRST, AppSettings.getBookmark());
        AppSettings.setOpenLastFileOnStartup(false);
        assertNull(AppSettings.getBookmark());
    }
}
