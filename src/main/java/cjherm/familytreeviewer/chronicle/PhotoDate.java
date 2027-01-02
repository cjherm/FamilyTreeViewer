package cjherm.familytreeviewer.chronicle;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The day a photo was taken, as the camera wrote it into the file (Exif {@code DateTimeOriginal}): JPG, PNG, WebP,
 * TIFF and the camera RAW formats built like TIFF (e.g. NEF, CR2, DNG, ARW). Other dates in the file (last change,
 * digitised) are ignored, because for scans they say nothing about the picture. Some scanners write the day of the
 * scan as the day taken, so the date is only good as a suggestion.
 */
public final class PhotoDate {

    /** The Exif data stands at the start of the files; PNG and WebP may have it at the end. */
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final int START_BYTES = 1024 * 1024;

    private static final int EXIF_DIRECTORY = 0x8769;
    private static final int DATE_TIME_ORIGINAL = 0x9003;
    private static final int ENTRY_LENGTH = 12;
    private static final Pattern DATE = Pattern.compile("(\\d{4})[:\\-/.](\\d{2})[:\\-/.](\\d{2}).*", Pattern.DOTALL);
    /** Before the first photograph a date is a mistake. */
    private static final int FIRST_YEAR = 1826;

    private PhotoDate() {
    }

    /** The day, or empty if the file has none (or only an impossible one, e.g. of a camera with a wrong clock). */
    public static Optional<LocalDate> of(Path file, LocalDate today) throws IOException {
        byte[] start = read(file, START_BYTES);
        boolean exifAnywhere = startsWith(start, 0, "RIFF") || startsWith(start, 1, "PNG");
        byte[] data = exifAnywhere && start.length == START_BYTES ? read(file, MAX_BYTES) : start;
        try {
            return taken(data).filter(day -> day.getYear() >= FIRST_YEAR && !day.isAfter(today));
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            return Optional.empty(); // damaged or cut off
        }
    }

    private static byte[] read(Path file, int max) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return in.readNBytes(max);
        }
    }

    private static Optional<LocalDate> taken(byte[] data) {
        int tiff = tiffStart(data);
        return tiff < 0 ? Optional.empty() : original(ByteBuffer.wrap(data, tiff, data.length - tiff).slice());
    }

    /** Where the Exif data (a small TIFF) starts, or -1. */
    private static int tiffStart(byte[] data) {
        if (startsWith(data, 0, "II") || startsWith(data, 0, "MM")) {
            return 0;
        }
        ByteBuffer buffer = ByteBuffer.wrap(data);
        if (data.length > 4 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8) {
            // JPG: segments with a marker and their length, until the picture starts
            int at = 2;
            while (at + 10 <= data.length && (data[at] & 0xFF) == 0xFF && (data[at + 1] & 0xFF) != 0xDA) {
                if ((data[at + 1] & 0xFF) == 0xE1 && startsWith(data, at + 4, "Exif\0\0")) {
                    return at + 10;
                }
                at += 2 + (buffer.getShort(at + 2) & 0xFFFF);
            }
        } else if (startsWith(data, 1, "PNG")) {
            return chunk(buffer, 8, 4, "eXIf", 12);
        } else if (startsWith(data, 0, "RIFF") && startsWith(data, 8, "WEBP")) {
            int start = chunk(buffer.order(ByteOrder.LITTLE_ENDIAN), 12, 0, "EXIF", 8);
            return start >= 0 && startsWith(data, start, "Exif\0\0") ? start + 6 : start;
        }
        return -1;
    }

    /**
     * Looks for a chunk of a PNG or WebP file.
     *
     * @param nameAt where the name stands in a chunk (the length takes the other four of the first eight bytes)
     * @param extra  bytes of a chunk besides its content
     * @return start of its content, or -1
     */
    private static int chunk(ByteBuffer buffer, int first, int nameAt, String name, int extra) {
        long at = first;
        while (at + 8 <= buffer.capacity()) {
            long length = buffer.getInt((int) at + 4 - nameAt) & 0xFFFFFFFFL;
            if (startsWith(buffer.array(), (int) at + nameAt, name)) {
                return (int) at + 8;
            }
            at += length + extra + (extra == 8 ? length % 2 : 0); // WebP: even lengths
        }
        return -1;
    }

    private static Optional<LocalDate> original(ByteBuffer tiff) {
        tiff.order(tiff.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        int exif = entry(tiff, tiff.getInt(4), EXIF_DIRECTORY);
        if (exif < 0) {
            return Optional.empty();
        }
        int date = entry(tiff, tiff.getInt(exif + 8), DATE_TIME_ORIGINAL);
        if (date < 0) {
            return Optional.empty();
        }
        byte[] text = new byte[Math.max(0, Math.min(tiff.getInt(date + 4), 19))];
        tiff.get(tiff.getInt(date + 8), text);
        Matcher matcher = DATE.matcher(new String(text, StandardCharsets.US_ASCII));
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3))));
        } catch (DateTimeException e) {
            return Optional.empty(); // e.g. 0000:00:00
        }
    }

    /** Position of the entry with the tag in the directory, or -1. */
    private static int entry(ByteBuffer tiff, int directory, int tag) {
        int count = tiff.getShort(directory) & 0xFFFF;
        for (int i = 0; i < count; i++) {
            int at = directory + 2 + i * ENTRY_LENGTH;
            if ((tiff.getShort(at) & 0xFFFF) == tag) {
                return at;
            }
        }
        return -1;
    }

    private static boolean startsWith(byte[] data, int at, String text) {
        if (at < 0 || at + text.length() > data.length) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (data[at + i] != text.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
