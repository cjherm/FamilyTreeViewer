package cjherm.familytreeviewer.ui.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.junit.jupiter.api.Test;

/** The word marked by a double-click. */
class SelectableTextTest {

    private static String word(String text, int index) {
        int[] word = SelectableText.wordAt(text, index, Locale.GERMAN);
        return text.substring(word[0], word[1]);
    }

    @Test
    void wordAtTheClick() {
        String text = "Eva Müller, Ärztin.";
        assertEquals("Eva", word(text, 0));
        assertEquals("Müller", word(text, 4));
        assertEquals("Müller", word(text, 9));
        assertEquals("Ärztin", word(text, 14));
        assertEquals(".", word(text, text.length()));
        assertEquals("", word("", 0));
    }
}
