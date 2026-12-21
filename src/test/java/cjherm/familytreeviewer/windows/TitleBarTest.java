package cjherm.familytreeviewer.windows;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TitleBarTest {

    @Test
    void colorRefSwapsRedAndBlue() {
        assertEquals(0x2F3B1E, TitleBar.colorRef(0x1E3B2F));
        assertEquals(0x6AB0D4, TitleBar.colorRef(0xD4B06A));
        assertEquals(0x000000, TitleBar.colorRef(0x000000));
        assertEquals(0xFFFFFF, TitleBar.colorRef(0xFFFFFF));
    }
}
