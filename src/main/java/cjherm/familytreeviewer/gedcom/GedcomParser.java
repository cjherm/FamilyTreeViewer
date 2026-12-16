package cjherm.familytreeviewer.gedcom;

import cjherm.familytreeviewer.texts.Texts;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a GEDCOM file (5.5 / 5.5.1) into a tree of {@link GedcomNode}s.
 */
public final class GedcomParser {

    private static final Pattern LINE =
            Pattern.compile("^\\s*(\\d+)\\s+(?:(@[^@]+@)\\s+)?(\\S+)(?: (.*))?$");
    private static final Pattern CHAR_LINE =
            Pattern.compile("^\\s*1\\s+CHAR\\s+(\\S+)", Pattern.MULTILINE);

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    /** Returns the level-0 records (HEAD, INDI, FAM, ..., TRLR). */
    public List<GedcomNode> parse(Path file) throws IOException, GedcomParseException {
        return parse(decode(Files.readAllBytes(file)));
    }

    public List<GedcomNode> parse(String content) throws GedcomParseException {
        List<GedcomNode> records = new ArrayList<>();
        Deque<GedcomNode> stack = new ArrayDeque<>();

        String[] lines = content.split("\\r\\n|\\r|\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                continue;
            }
            Matcher m = LINE.matcher(line);
            if (!m.matches()) {
                throw new GedcomParseException(Texts.get("gedcom.invalidLine", i + 1, line));
            }
            int level = Integer.parseInt(m.group(1));
            String xref = m.group(2);
            String tag = m.group(3).toUpperCase();
            String value = m.group(4);

            while (!stack.isEmpty() && stack.peek().getLevel() >= level) {
                stack.pop();
            }

            // Append continuation lines directly to the value of the parent node.
            if ((tag.equals("CONT") || tag.equals("CONC")) && !stack.isEmpty()) {
                GedcomNode parent = stack.peek();
                String sep = tag.equals("CONT") ? "\n" : "";
                parent.setValue(parent.getValue() + sep + (value == null ? "" : value));
                continue;
            }

            GedcomNode node = new GedcomNode(level, xref, tag, value);
            if (level == 0) {
                records.add(node);
            } else if (stack.isEmpty()) {
                throw new GedcomParseException(Texts.get("gedcom.lineWithoutRecord", i + 1, line));
            } else {
                stack.peek().addChild(node);
            }
            stack.push(node);
        }

        if (records.isEmpty() || !records.get(0).getTag().equals("HEAD")) {
            throw new GedcomParseException(Texts.get("gedcom.noHeader"));
        }
        return records;
    }

    /**
     * Determines the character encoding from the BOM or the {@code 1 CHAR} entry in the header.
     * ANSEL is only supported approximately (as ISO-8859-1).
     */
    static String decode(byte[] bytes) {
        if (startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (startsWith(bytes, 0xFF, 0xFE)) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (startsWith(bytes, 0xFE, 0xFF)) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }

        String head = new String(bytes, 0, Math.min(bytes.length, 4096), StandardCharsets.ISO_8859_1);
        Matcher m = CHAR_LINE.matcher(head);
        String declared = m.find() ? m.group(1).toUpperCase() : "";

        return switch (declared) {
            case "UTF-8", "UTF8" -> new String(bytes, StandardCharsets.UTF_8);
            case "UNICODE" -> new String(bytes, StandardCharsets.UTF_16LE);
            case "ANSI" -> new String(bytes, WINDOWS_1252);
            case "ANSEL" -> new String(bytes, StandardCharsets.ISO_8859_1);
            default -> decodeUtf8OrFallback(bytes);
        };
    }

    private static String decodeUtf8OrFallback(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, WINDOWS_1252);
        }
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((bytes[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
