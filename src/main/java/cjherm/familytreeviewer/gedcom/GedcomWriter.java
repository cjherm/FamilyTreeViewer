package cjherm.familytreeviewer.gedcom;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Writes a tree of {@link GedcomNode}s as a GEDCOM file (UTF-8, CRLF).
 * <p>
 * Multi-line values are written as {@code CONT} lines, very long lines are wrapped with
 * {@code CONC}, so the GEDCOM line length of 255 characters is respected.
 */
public final class GedcomWriter {

    /** Maximum length of a value per line (rest of the line: level, tag, spaces). */
    static final int MAX_VALUE_LENGTH = 200;

    private static final String NEWLINE = "\r\n";

    public void write(List<GedcomNode> records, Path file) throws IOException {
        Files.writeString(file, format(records), StandardCharsets.UTF_8);
    }

    /**
     * Returns the file content. The encoding entry in the header ({@code 1 CHAR}) is set to
     * UTF-8, because the file is always written in UTF-8.
     */
    public String format(List<GedcomNode> records) {
        records.stream()
                .filter(r -> r.getTag().equals("HEAD"))
                .findFirst()
                .ifPresent(head -> head.setChildValue("CHAR", "UTF-8"));

        StringBuilder out = new StringBuilder();
        for (GedcomNode record : records) {
            writeNode(out, record);
        }
        return out.toString();
    }

    private static void writeNode(StringBuilder out, GedcomNode node) {
        String[] lines = node.getValue().split("\n", -1);
        writeLine(out, node.getLevel(), node.getXref(), node.getTag(), lines[0]);
        for (int i = 1; i < lines.length; i++) {
            writeLine(out, node.getLevel() + 1, null, "CONT", lines[i]);
        }
        for (GedcomNode child : node.getChildren()) {
            writeNode(out, child);
        }
    }

    /** Writes one line; if the value is too long, CONC lines follow. */
    private static void writeLine(StringBuilder out, int level, String xref, String tag, String value) {
        String rest = value;
        String first = rest;
        if (rest.length() > MAX_VALUE_LENGTH) {
            int split = splitPoint(rest);
            first = rest.substring(0, split);
            rest = rest.substring(split);
        } else {
            rest = "";
        }
        appendLine(out, level, xref, tag, first);

        while (!rest.isEmpty()) {
            String chunk = rest;
            if (rest.length() > MAX_VALUE_LENGTH) {
                int split = splitPoint(rest);
                chunk = rest.substring(0, split);
                rest = rest.substring(split);
            } else {
                rest = "";
            }
            appendLine(out, level + 1, null, "CONC", chunk);
        }
    }

    /**
     * Chooses the split point so that no space ends up at the end or start of a line
     * (some programs remove such spaces when reading).
     */
    private static int splitPoint(String value) {
        int split = MAX_VALUE_LENGTH;
        while (split > 1 && (value.charAt(split) == ' ' || value.charAt(split - 1) == ' ')) {
            split--;
        }
        return split > 1 ? split : MAX_VALUE_LENGTH;
    }

    private static void appendLine(StringBuilder out, int level, String xref, String tag, String value) {
        out.append(level);
        if (xref != null) {
            out.append(' ').append(xref);
        }
        out.append(' ').append(tag);
        if (!value.isEmpty()) {
            out.append(' ').append(value);
        }
        out.append(NEWLINE);
    }
}
