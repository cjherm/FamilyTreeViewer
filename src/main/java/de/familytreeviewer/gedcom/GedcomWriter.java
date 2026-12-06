package de.familytreeviewer.gedcom;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Schreibt einen Baum aus {@link GedcomNode}s als GEDCOM-Datei (UTF-8, CRLF).
 * <p>
 * Mehrzeilige Werte werden als {@code CONT}-Zeilen geschrieben, sehr lange Zeilen
 * mit {@code CONC} umbrochen, damit die GEDCOM-Zeilenlänge von 255 Zeichen eingehalten wird.
 */
public final class GedcomWriter {

    /** Maximale Länge eines Werts pro Zeile (Rest der Zeile: Ebene, Tag, Leerzeichen). */
    static final int MAX_VALUE_LENGTH = 200;

    private static final String NEWLINE = "\r\n";

    public void write(List<GedcomNode> records, Path file) throws IOException {
        Files.writeString(file, format(records), StandardCharsets.UTF_8);
    }

    /**
     * Liefert den Dateiinhalt. Die Kodierungsangabe im Kopf ({@code 1 CHAR}) wird dabei
     * auf UTF-8 gesetzt, da immer in UTF-8 geschrieben wird.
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

    /** Schreibt eine Zeile; ist der Wert zu lang, folgen CONC-Zeilen. */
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
     * Trennstelle so wählen, dass kein Leerzeichen am Zeilenende oder -anfang steht
     * (manche Programme entfernen solche Leerzeichen beim Einlesen).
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
