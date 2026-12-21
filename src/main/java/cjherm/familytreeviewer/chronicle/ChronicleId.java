package cjherm.familytreeviewer.chronicle;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * The fixed ID of a chronicle, stored in its GEDCOM header ({@code _FTV_ID}). A file without one gets the SHA-1 of
 * its path: the same key this PC used before chronicles had an ID, so what it remembers about the file (last person,
 * pages) is found again. A new chronicle gets a random one.
 */
public final class ChronicleId {

    private ChronicleId() {
    }

    /** The ID of a file that has none yet: SHA-1 (hex) of its absolute path in lower case. */
    public static String ofPath(Path file) {
        String path = file.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(path.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A new random ID (32 hex digits). */
    public static String random() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
