package cjherm.familytreeviewer.chronicle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The day a photo was taken, from small files made here. */
class PhotoDateTest {

    private static final LocalDate TODAY = LocalDate.of(2027, 1, 2);
    private static final Optional<LocalDate> TAKEN = Optional.of(LocalDate.of(2019, 6, 12));

    @TempDir
    Path dir;

    private Optional<LocalDate> read(byte[]... parts) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            all.write(part);
        }
        Path file = dir.resolve("photo");
        Files.write(file, all.toByteArray());
        return PhotoDate.of(file, TODAY);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] number(int value, int length, ByteOrder order) {
        ByteBuffer buffer = ByteBuffer.allocate(length).order(order);
        return (length == 2 ? buffer.putShort((short) value) : buffer.putInt(value)).array();
    }

    /** A TIFF with one entry pointing to the Exif directory, which has one entry with the date. */
    private static byte[] tiff(ByteOrder order, int dateTag, String date) {
        ByteBuffer b = ByteBuffer.allocate(64).order(order);
        b.put(bytes(order == ByteOrder.LITTLE_ENDIAN ? "II" : "MM")).putShort((short) 42).putInt(8);
        b.putShort((short) 1).putShort((short) 0x8769).putShort((short) 4).putInt(1).putInt(26).putInt(0);
        b.putShort((short) 1).putShort((short) dateTag).putShort((short) 2).putInt(20).putInt(44).putInt(0);
        return b.put(bytes(date)).array();
    }

    private static byte[] taken(String date) {
        return tiff(ByteOrder.LITTLE_ENDIAN, 0x9003, date);
    }

    private Optional<LocalDate> jpg(byte[] tiff) throws IOException {
        return read(bytes("\u00FF\u00D8\u00FF\u00E0"), number(6, 2, ByteOrder.BIG_ENDIAN), bytes("JFIF"),
                bytes("\u00FF\u00E1"), number(8 + tiff.length, 2, ByteOrder.BIG_ENDIAN), bytes("Exif\0\0"), tiff,
                bytes("\u00FF\u00DA"));
    }

    @Test
    void everyKindOfFile() throws IOException {
        byte[] tiff = taken("2019:06:12 14:03:55");
        assertEquals(TAKEN, jpg(tiff));
        assertEquals(TAKEN, jpg(tiff(ByteOrder.BIG_ENDIAN, 0x9003, "2019:06:12 14:03:55")));
        assertEquals(TAKEN, read(tiff), "TIFF and RAW");
        assertEquals(TAKEN, read(bytes("\u0089PNG\r\n\u001A\n"), number(3, 4, ByteOrder.BIG_ENDIAN), bytes("tEXtabcCRC_"),
                number(tiff.length, 4, ByteOrder.BIG_ENDIAN), bytes("eXIf"), tiff, bytes("CRC_")));
        assertEquals(TAKEN, read(bytes("RIFF____WEBPVP8 "), number(3, 4, ByteOrder.LITTLE_ENDIAN), bytes("abc_EXIF"),
                number(tiff.length, 4, ByteOrder.LITTLE_ENDIAN), tiff));
    }

    @Test
    void impossibleDatesAreLeftOut() throws IOException {
        for (String date : new String[] {"0000:00:00 00:00:00", "2019:13:40 00:00:00", "2031:01:01 00:00:00",
                "1601:01:01 00:00:00", "    :  :     :  :  ", "unknown"}) {
            assertEquals(Optional.empty(), jpg(taken(date)), date);
        }
    }

    @Test
    void onlyTheDayTakenCounts() throws IOException {
        assertEquals(Optional.empty(), jpg(tiff(ByteOrder.LITTLE_ENDIAN, 0x9004, "2019:06:12 14:03:55")), "digitised");
    }

    @Test
    void filesWithoutOrWithDamagedDataHaveNoDate() throws IOException {
        assertEquals(Optional.empty(), read(new byte[0]));
        assertEquals(Optional.empty(), read(bytes("just text")));
        assertEquals(Optional.empty(), read(bytes("\u00FF\u00D8\u00FF\u00DA")));
        byte[] tiff = taken("2019:06:12 14:03:55");
        for (int length = 0; length < tiff.length; length++) {
            byte[] cut = java.util.Arrays.copyOf(tiff, length);
            jpg(cut);
            read(cut); // must not fail
        }
        byte[] wrong = tiff.clone();
        wrong[4] = (byte) 0xFF;
        wrong[7] = (byte) 0xFF; // a negative position
        assertEquals(Optional.empty(), read(wrong));
    }
}
