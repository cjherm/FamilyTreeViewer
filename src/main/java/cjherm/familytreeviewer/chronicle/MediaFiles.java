package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.model.MediaType;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * The media folder of a chronicle ({@code Media\Photos}, {@code Media\Videos}, {@code Media\Audio} next to the
 * chronicle file; English names on purpose, independent of the program's language, user 2026-12-21) and the
 * fingerprint that recognises a media file again, even renamed.
 */
public final class MediaFiles {

    /** The media folder next to the chronicle file. Never rename it: chronicles store paths below it. */
    public static final String MEDIA_FOLDER = "Media";
    /** Bytes read from the start and from the end of a file for its fingerprint. */
    private static final int FINGERPRINT_PART = 64 * 1024;
    /** Longest file name (without extension) in the media folder. */
    private static final int MAX_NAME_LENGTH = 80;

    /**
     * Size and fingerprint of a file.
     *
     * @param fingerprint SHA-256 (first 32 hex digits) of the size and the first and last 64 KB: fast even for long
     *                    videos, and two different photos practically never share it
     */
    public record Info(long size, String fingerprint) {
    }

    private MediaFiles() {
    }

    /** The subfolder for a type, relative with "/", e.g. {@code Media/Photos}. */
    public static String folder(MediaType type) {
        return MEDIA_FOLDER + "/" + switch (type) {
            case IMAGE -> "Photos";
            case VIDEO -> "Videos";
            case AUDIO -> "Audio";
        };
    }

    /** {@code true} for a medium in the chronicle's own media folder (copied there by the program). */
    public static boolean isInMediaFolder(String file) {
        return file.startsWith(MEDIA_FOLDER + "/");
    }

    /** {@code true} for a medium left where it was (stored with its absolute path). */
    public static boolean isAbsolute(String file) {
        try {
            return Path.of(file).isAbsolute();
        } catch (InvalidPathException e) {
            return false;
        }
    }

    public static Info info(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = channel.size();
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(ByteBuffer.allocate(Long.BYTES).putLong(size).flip());
            read(channel, 0, (int) Math.min(size, FINGERPRINT_PART), digest);
            if (size > FINGERPRINT_PART) {
                long start = Math.max(FINGERPRINT_PART, size - FINGERPRINT_PART);
                read(channel, start, (int) (size - start), digest);
            }
            return new Info(size, HexFormat.of().formatHex(digest.digest()).substring(0, 32));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void read(FileChannel channel, long position, int length, MessageDigest digest)
            throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, position + buffer.position()) < 0) {
                break;
            }
        }
        digest.update(buffer.flip());
    }

    /**
     * A free path in the media folder for a file: {@code Media/Photos/<name>.jpg}, with {@code _2}, {@code _3}, …
     * added while the name is taken.
     *
     * @param name  wanted name without extension (e.g. the original file name or a title); characters Windows does
     *              not allow are replaced, and it is shortened if needed
     * @param taken whether a path (compared in lower case) is already used
     */
    public static String freePath(MediaType type, String name, String extension, Predicate<String> taken) {
        String base = name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        base = base.replaceAll("[. ]+$", "");
        if (base.length() > MAX_NAME_LENGTH) {
            base = base.substring(0, MAX_NAME_LENGTH).strip();
        }
        if (base.isEmpty() || base.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])")) {
            base = "medium" + (base.isEmpty() ? "" : "_" + base);
        }
        String ext = extension.toLowerCase(Locale.ROOT);
        String path = folder(type) + "/" + base + ext;
        for (int i = 2; taken.test(path.toLowerCase(Locale.ROOT)); i++) {
            path = folder(type) + "/" + base + "_" + i + ext;
        }
        return path;
    }

    /** Removes the empty type folders and the empty media folder of a chronicle folder. */
    static void deleteEmptyFolders(Path chronicleFolder) {
        Path media = chronicleFolder.resolve(MEDIA_FOLDER);
        for (MediaType type : MediaType.values()) {
            deleteIfEmpty(chronicleFolder.resolve(folder(type)));
        }
        deleteIfEmpty(media);
    }

    private static void deleteIfEmpty(Path folder) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (var entries = Files.list(folder)) {
            if (entries.findAny().isEmpty()) {
                Files.delete(folder);
            }
        } catch (IOException e) {
            // stays; it does no harm
        }
    }
}
