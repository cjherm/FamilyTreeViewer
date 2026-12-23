package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A PDF being drawn: pages, text in the fonts of the book (embedded, so umlauts and Polish letters work on every
 * PC), lines and the oval portrait. All positions are in points (1/72 inch) from the <b>top</b> left corner.
 * The colours are here and not in the style sheet, because CSS only reaches JavaFX: ink-saving versions of the
 * book's colours on white paper.
 */
final class PdfCanvas implements Closeable {

    /** A4 in points: short and long side. */
    static final double A4_SHORT = PDRectangle.A4.getWidth();
    static final double A4_LONG = PDRectangle.A4.getHeight();

    static final Color INK = new Color(0x26, 0x26, 0x26);
    static final Color MUTED = new Color(0x66, 0x66, 0x66);
    static final Color GREEN = new Color(0x1E, 0x5A, 0x43);
    static final Color RULE = new Color(0xB8, 0xC9, 0xC0);
    static final Color WEEKEND = new Color(0xF1, 0xF6, 0xF3);

    /** The fonts of the book look. */
    enum Font {
        TEXT("AlegreyaSans-Regular.ttf"), BOLD("AlegreyaSans-Bold.ttf"), TITLE("CormorantGaramond-SemiBold.ttf");

        private final String file;

        Font(String file) {
            this.file = file;
        }
    }

    private static final String FONT_FOLDER = "/cjherm/familytreeviewer/ui/theme/fonts/";
    /** Shown for characters that no font has. */
    private static final int REPLACEMENT = '?';
    /** Bézier control point distance that makes a quarter of an ellipse. */
    private static final double ELLIPSE = 0.5523;

    /** A font of the document and the letters it has. */
    private record Face(TrueTypeFont file, PDFont font, CmapLookup letters) {
        boolean has(int codePoint) {
            return letters.getGlyphId(codePoint) > 0;
        }
    }

    /** Neighbouring characters shown in the same font. */
    private record Run(Face face, String text) {
    }

    private final PDDocument document = new PDDocument();
    private final Map<Font, Face> faces = new EnumMap<>(Font.class);
    /** For letters the book's fonts lack (e.g. Cyrillic or Greek); loaded when needed first. */
    private Face fallback;
    private boolean fallbackTried;
    private PDPageContentStream out;
    private double height;

    PdfCanvas(String title) throws IOException {
        document.getDocumentInformation().setTitle(title);
        document.getDocumentInformation().setCreator("FamilyTreeViewer");
        document.getDocumentCatalog().setLanguage(Texts.locale().toLanguageTag());
        try {
            for (Font font : Font.values()) {
                try (InputStream in = PdfCanvas.class.getResourceAsStream(FONT_FOLDER + font.file)) {
                    if (in == null) {
                        throw new IOException("Font missing: " + font.file);
                    }
                    faces.put(font, load(in.readAllBytes()));
                }
            }
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    private Face load(byte[] bytes) throws IOException {
        TrueTypeFont file = new TTFParser().parse(new RandomAccessReadBuffer(bytes));
        return new Face(file, PDType0Font.load(document, file, true), file.getUnicodeCmapLookup());
    }

    // --- Pages -------------------------------------------------------------

    /** Starts a new page; everything is drawn on it from now on. */
    void newPage(double width, double height) throws IOException {
        endPage();
        PDPage page = new PDPage(new PDRectangle((float) width, (float) height));
        document.addPage(page);
        this.height = height;
        out = new PDPageContentStream(document, page);
    }

    int pageCount() {
        return document.getNumberOfPages();
    }

    /** Goes back to an earlier page (from 0) to add something, e.g. "page 1 of 3" once the number is known. */
    void reopenPage(int index) throws IOException {
        endPage();
        PDPage page = document.getPage(index);
        height = page.getMediaBox().getHeight();
        out = new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true);
    }

    private void endPage() throws IOException {
        if (out != null) {
            out.close();
            out = null;
        }
    }

    /** The finished file. */
    byte[] toBytes() throws IOException {
        endPage();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        document.save(bytes);
        return bytes.toByteArray();
    }

    @Override
    public void close() throws IOException {
        endPage();
        document.close();
        for (Face face : faces.values()) {
            face.file().close();
        }
        if (fallback != null) {
            fallback.file().close();
        }
    }

    // --- Text ----------------------------------------------------------------

    /** One line of text; {@code baseline} is where the letters stand. */
    void text(String text, Font font, double size, Color color, double x, double baseline) throws IOException {
        out.beginText();
        out.setNonStrokingColor(color);
        out.newLineAtOffset((float) x, (float) (height - baseline));
        for (Run run : runs(text, font)) {
            out.setFont(run.face().font(), (float) size);
            out.showText(run.text());
        }
        out.endText();
    }

    /** Like {@link #text}, ending at {@code right}. */
    void textRight(String text, Font font, double size, Color color, double right, double baseline)
            throws IOException {
        text(text, font, size, color, right - width(text, font, size), baseline);
    }

    double width(String text, Font font, double size) throws IOException {
        double width = 0;
        for (Run run : runs(text, font)) {
            width += run.face().font().getStringWidth(run.text());
        }
        return width / 1000 * size;
    }

    /**
     * Breaks the text into lines of at most {@code maxWidth}: at its own line breaks and between words, inside a
     * word only if it is wider than a line.
     */
    List<String> wrap(String text, Font font, double size, double maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\\R", -1)) {
            String line = "";
            for (String word : paragraph.strip().split("\\s+")) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (width(longer, font, size) <= maxWidth) {
                    line = longer;
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line);
                }
                line = word;
                while (width(line, font, size) > maxWidth && line.codePointCount(0, line.length()) > 1) {
                    int end = fitting(line, font, size, maxWidth);
                    lines.add(line.substring(0, end));
                    line = line.substring(end);
                }
            }
            lines.add(line);
        }
        return lines;
    }

    /** How many chars of the word fit into the width (at least one character). */
    private int fitting(String word, Font font, double size, double maxWidth) throws IOException {
        int end = word.offsetByCodePoints(0, 1);
        while (end < word.length()) {
            int next = word.offsetByCodePoints(end, 1);
            if (width(word.substring(0, next), font, size) > maxWidth) {
                break;
            }
            end = next;
        }
        return end;
    }

    /** Splits the text by the font that has its letters; characters no font has become "?". */
    private List<Run> runs(String text, Font font) {
        List<Run> runs = new ArrayList<>();
        Face main = faces.get(font);
        Face current = main;
        StringBuilder part = new StringBuilder();
        for (int codePoint : text.codePoints().toArray()) {
            if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
                codePoint = ' ';
            } else if (Character.isISOControl(codePoint) || Character.getType(codePoint) == Character.FORMAT) {
                continue; // invisible, e.g. a soft hyphen or a byte order mark
            }
            Face face = main;
            if (!main.has(codePoint)) {
                if (fallback() != null && fallback().has(codePoint)) {
                    face = fallback();
                } else {
                    codePoint = REPLACEMENT;
                }
            }
            if (face != current && !part.isEmpty()) {
                runs.add(new Run(current, part.toString()));
                part.setLength(0);
            }
            current = face;
            part.appendCodePoint(codePoint);
        }
        if (!part.isEmpty()) {
            runs.add(new Run(current, part.toString()));
        }
        return runs;
    }

    /** Segoe UI of Windows, or {@code null} if it is not there. */
    private Face fallback() {
        if (!fallbackTried) {
            fallbackTried = true;
            String windows = System.getenv("WINDIR");
            Path file = Path.of(windows == null ? "C:\\Windows" : windows, "Fonts", "segoeui.ttf");
            try {
                fallback = load(Files.readAllBytes(file));
            } catch (IOException e) {
                Log.warn("file", "No font for further letters in the PDF", e);
            }
        }
        return fallback;
    }

    // --- Shapes ----------------------------------------------------------------

    void line(double x1, double y1, double x2, double y2, double width, Color color) throws IOException {
        out.setStrokingColor(color);
        out.setLineWidth((float) width);
        out.moveTo((float) x1, (float) (height - y1));
        out.lineTo((float) x2, (float) (height - y2));
        out.stroke();
    }

    void fill(double x, double y, double width, double height, Color color) throws IOException {
        out.setNonStrokingColor(color);
        out.addRect((float) x, (float) (this.height - y - height), (float) width, (float) height);
        out.fill();
    }

    /** The picture cut to an oval with a thin ring, like the portraits in the book. */
    void oval(BufferedImage picture, double x, double y, double width, double height) throws IOException {
        out.saveGraphicsState();
        ellipse(x, y, width, height);
        out.clip();
        out.drawImage(JPEGFactory.createFromImage(document, picture, 0.9f), (float) x,
                (float) (this.height - y - height), (float) width, (float) height);
        out.restoreGraphicsState();
        out.setStrokingColor(GREEN);
        out.setLineWidth(1.2f);
        ellipse(x, y, width, height);
        out.stroke();
    }

    private void ellipse(double x, double y, double width, double height) throws IOException {
        double rx = width / 2;
        double ry = height / 2;
        double cx = x + rx;
        double cy = this.height - y - ry;
        out.moveTo((float) (cx + rx), (float) cy);
        curve(cx + rx, cy + ry * ELLIPSE, cx + rx * ELLIPSE, cy + ry, cx, cy + ry);
        curve(cx - rx * ELLIPSE, cy + ry, cx - rx, cy + ry * ELLIPSE, cx - rx, cy);
        curve(cx - rx, cy - ry * ELLIPSE, cx - rx * ELLIPSE, cy - ry, cx, cy - ry);
        curve(cx + rx * ELLIPSE, cy - ry, cx + rx, cy - ry * ELLIPSE, cx + rx, cy);
        out.closePath();
    }

    private void curve(double x1, double y1, double x2, double y2, double x3, double y3) throws IOException {
        out.curveTo((float) x1, (float) y1, (float) x2, (float) y2, (float) x3, (float) y3);
    }
}
