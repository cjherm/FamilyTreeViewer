package cjherm.familytreeviewer.ui.person;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** When the text in the edit dialog counts as the user's own. */
class LifeTextFieldTest {

    @Test
    void onlyAChangedTextIsStored() {
        assertEquals("", LifeTextField.ownText("Geboren 1950.", "Geboren 1950."));
        assertEquals("", LifeTextField.ownText(" Geboren 1950.\n", "Geboren 1950."));
        assertEquals("", LifeTextField.ownText("  ", "Geboren 1950."));
        assertEquals("", LifeTextField.ownText("", ""));
        assertEquals("Eva kam 1950 zur Welt.", LifeTextField.ownText("Eva kam 1950 zur Welt. ", "Geboren 1950."));
    }
}
