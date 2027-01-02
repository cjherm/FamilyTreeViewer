package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Coordinates;
import cjherm.familytreeviewer.model.MediaDetails;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaMoment;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads and writes {@code chronik.xml}: family tree, media with persons, and portraits.
 *
 * <pre>{@code
 * <chronik version="4">
 *   <stammbaum>                                       <!-- since format version 4 -->
 *     <node tag="HEAD">
 *       <node tag="CHAR" value="UTF-8"/>
 *     </node>
 *     <node xref="@I1@" tag="INDI">                   <!-- GEDCOM structure, line by line -->
 *       <node tag="NAME" value="Heinrich /Müller/"/>
 *     </node>
 *   </stammbaum>
 *   <images>                                          <!-- since version 5 with size and fingerprint -->
 *     <image file="Media/Photos/Hochzeit.jpg" title="Hochzeit 1946" size="181530" fingerprint="9c1e…">
 *       <tag person="@I1@" x="0.4213" y="0.3102"/>   <!-- marked spot (relative 0..1) -->
 *       <tag person="@I2@"/>                          <!-- linked, without a spot -->
 *     </image>
 *     <media file="C:\Videos\Fest.mp4" title="Goldene Hochzeit">   <!-- since version 3: audio/video -->
 *       <tag person="@I1@" times="12.5@0.4213,0.3102 83"/>   <!-- appears in it, at these seconds (and spots) -->
 *     </media>
 *   </images>
 *   <portraits>                                       <!-- since format version 2 -->
 *     <portrait person="@I1@" image="Media/Photos/Hochzeit.jpg" x="0.4213" y="0.3102" size="0.2500"/>
 *   </portraits>
 * </chronik>
 * }</pre>
 * An image or video shown turned has {@code turns="1"} to {@code "3"} (times 90° clockwise, since program version 0.6.0). The
 * spots of tags and portraits in the file always belong to the image as it is in its file, not turned: programs that
 * do not know {@code turns} still find them. Also since 0.6.0, a medium can have the attributes {@code date} (as in
 * GEDCOM) and {@code place}, and a description in the element {@code <note>}; the tags of audio and video can have
 * {@code times}.
 * <p>
 * The family tree is stored as a mirror of the GEDCOM lines, so that data the program itself
 * does not evaluate is kept as well. A medium's {@code file} is relative to the chronicle's folder, or absolute for a
 * file left where it was; up to version 4 it was {@code media/<uuid>.<ext>} inside the chronicle file. Up to format version 3 it was stored as
 * {@code stammbaum.ged} next to {@code chronik.xml}; then {@code <stammbaum>} is missing here.
 */
public final class ChronicleXml {

    /**
     * Content of {@code chronik.xml}.
     *
     * @param records family tree, or {@code null} for older chronicles (format version up to 3)
     * @param version format version of the file; below 5 the media are inside the chronicle file
     */
    public record Content(List<GedcomNode> records, ChronicleData data, int version) {

        /** Content in the current format version. */
        public Content(List<GedcomNode> records, ChronicleData data) {
            this(records, data, ChronicleData.FORMAT_VERSION);
        }
    }

    private static final Pattern MOMENT =
            Pattern.compile("(\\d{1,9}(?:\\.\\d{1,9})?)(?:@([01]\\.\\d{1,9}),([01]\\.\\d{1,9}))?");

    private ChronicleXml() {
    }

    public static Content read(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return read(in);
        }
    }

    public static Content read(InputStream in) throws IOException {
        Document doc;
        try {
            doc = secureBuilder().parse(in);
        } catch (SAXException | ParserConfigurationException e) {
            throw new ProblemException(Problem.CHRONICLE_INVALID_XML, e, e.getMessage());
        }
        Element root = doc.getDocumentElement();
        if (!root.getTagName().equals("chronik")) {
            throw new ProblemException(Problem.CHRONICLE_NO_ROOT);
        }
        int version = parseVersion(root.getAttribute("version"));
        if (version > ChronicleData.FORMAT_VERSION) {
            throw new ProblemException(Problem.CHRONICLE_NEWER_VERSION, version);
        }

        List<GedcomNode> records = null;
        List<Element> trees = children(root, "stammbaum");
        if (!trees.isEmpty()) {
            records = new ArrayList<>();
            for (Element record : children(trees.get(0), "node")) {
                records.add(readNode(record, 0));
            }
        }

        ChronicleData data = new ChronicleData();
        for (Element image : elements(root, "images", "image", "media")) {
            String file = image.getAttribute("file");
            if (file.isBlank() || data.getMediaItem(file) != null) {
                continue;
            }
            List<MediaTag> tags = new ArrayList<>();
            for (Element tag : children(image, "tag")) {
                String person = tag.getAttribute("person");
                if (person.isBlank()) {
                    continue;
                }
                // Audio/video has no spot, only "appears in it".
                boolean spot = image.getTagName().equals("image");
                Double x = spot ? parseCoordinate(tag.getAttribute("x")) : null;
                Double y = spot ? parseCoordinate(tag.getAttribute("y")) : null;
                tags.add(x != null && y != null ? new MediaTag(person, x, y)
                        : new MediaTag(person, null, null, spot ? List.of() : parseMoments(tag.getAttribute("times"))));
            }
            String title = image.getAttribute("title");
            String fingerprint = image.getAttribute("fingerprint");
            MediaItem item = new MediaItem(file, title.isEmpty() ? null : title, tags,
                    parseSize(image.getAttribute("size")), fingerprint.isBlank() ? null : fingerprint)
                    .withDetails(readDetails(image));
            data.addMediaItem(item.type() != MediaType.AUDIO ? item.turned(parseTurns(image.getAttribute("turns"))) : item);
        }
        for (Element portrait : elements(root, "portraits", "portrait")) {
            String person = portrait.getAttribute("person");
            String file = portrait.getAttribute("image");
            Double x = parseCoordinate(portrait.getAttribute("x"));
            Double y = parseCoordinate(portrait.getAttribute("y"));
            Double size = parseCoordinate(portrait.getAttribute("size"));
            // Incomplete entries and portraits of missing images are skipped.
            MediaItem source = data.getMediaItem(file);
            if (!person.isBlank() && source != null && source.isImage() && x != null && y != null && size != null) {
                data.setPortrait(new Portrait(person, file, x, y, size).turned(source.quarterTurns()));
            }
        }
        return new Content(records, data, version);
    }

    /**
     * Writes to a temporary file first and then replaces {@code file} in one step, so that a
     * crash while writing never leaves half a file behind.
     */
    public static void write(List<GedcomNode> records, ChronicleData data, Path file) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            write(records, data, out);
        }
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** @param records family tree, or {@code null} for a file without {@code <stammbaum>} */
    public static void write(List<GedcomNode> records, ChronicleData data, OutputStream out) throws IOException {
        try {
            Document doc = secureBuilder().newDocument();
            Element root = doc.createElement("chronik");
            root.setAttribute("version", String.valueOf(ChronicleData.FORMAT_VERSION));
            doc.appendChild(root);

            if (records != null) {
                Element tree = doc.createElement("stammbaum");
                root.appendChild(tree);
                for (GedcomNode record : records) {
                    tree.appendChild(writeNode(doc, record));
                }
            }

            Element images = doc.createElement("images");
            root.appendChild(images);
            for (MediaItem image : data.getMediaItems()) {
                Element element = doc.createElement(image.isImage() ? "image" : "media");
                element.setAttribute("file", image.file());
                if (image.title() != null) {
                    element.setAttribute("title", image.title());
                }
                if (image.size() != null) {
                    element.setAttribute("size", String.valueOf(image.size()));
                }
                if (image.fingerprint() != null) {
                    element.setAttribute("fingerprint", image.fingerprint());
                }
                if (image.quarterTurns() != 0) {
                    element.setAttribute("turns", String.valueOf(image.quarterTurns()));
                }
                writeDetails(doc, element, image.details());
                for (MediaTag tag : image.turned(-image.quarterTurns()).tags()) {
                    Element t = doc.createElement("tag");
                    t.setAttribute("person", tag.personId());
                    if (tag.isPositioned() && image.isImage()) {
                        t.setAttribute("x", format(tag.x()));
                        t.setAttribute("y", format(tag.y()));
                    }
                    if (!tag.moments().isEmpty() && !image.isImage()) {
                        t.setAttribute("times", tag.moments().stream().map(ChronicleXml::moment)
                                .collect(Collectors.joining(" ")));
                    }
                    element.appendChild(t);
                }
                images.appendChild(element);
            }
            if (!data.getPortraits().isEmpty()) {
                Element portraits = doc.createElement("portraits");
                root.appendChild(portraits);
                for (Portrait shown : data.getPortraits()) {
                    Portrait portrait = shown.turned(-data.getMediaItem(shown.file()).quarterTurns());
                    Element p = doc.createElement("portrait");
                    p.setAttribute("person", portrait.personId());
                    p.setAttribute("image", portrait.file());
                    p.setAttribute("x", format(portrait.x()));
                    p.setAttribute("y", format(portrait.y()));
                    p.setAttribute("size", format(portrait.size()));
                    portraits.appendChild(p);
                }
            }

            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            transformer.transform(new DOMSource(doc), new StreamResult(out));
        } catch (ParserConfigurationException | TransformerException e) {
            throw new ProblemException(Problem.CHRONICLE_WRITE_FAILED, e, e.getMessage());
        }
    }

    private static MediaDetails readDetails(Element medium) {
        List<Element> notes = children(medium, "note");
        return new MediaDetails(medium.getAttribute("date"), medium.getAttribute("place"),
                notes.isEmpty() ? null : notes.get(0).getTextContent(), readPoint(medium));
    }

    /** Where the place is on the map, {@code null} if it is missing or not readable. */
    private static Coordinates readPoint(Element medium) {
        try {
            return !medium.hasAttribute("latitude") ? null : new Coordinates(
                    Double.parseDouble(medium.getAttribute("latitude")),
                    Double.parseDouble(medium.getAttribute("longitude")));
        } catch (NumberFormatException e) {
            return null; // it is looked up again
        }
    }

    private static void writeDetails(Document doc, Element medium, MediaDetails details) {
        if (details.date() != null) {
            medium.setAttribute("date", xmlSafe(details.date()));
        }
        if (details.place() != null) {
            medium.setAttribute("place", xmlSafe(details.place()));
            if (details.point() != null) {
                medium.setAttribute("latitude", String.format(Locale.ROOT, "%.5f", details.point().latitude()));
                medium.setAttribute("longitude", String.format(Locale.ROOT, "%.5f", details.point().longitude()));
            }
        }
        if (details.note() != null) {
            Element note = doc.createElement("note");
            note.setTextContent(xmlSafe(details.note()));
            medium.appendChild(note);
        }
    }

    private static Element writeNode(Document doc, GedcomNode node) {
        Element element = doc.createElement("node");
        if (node.getXref() != null) {
            element.setAttribute("xref", xmlSafe(node.getXref()));
        }
        element.setAttribute("tag", xmlSafe(node.getTag()));
        if (!node.getValue().isEmpty()) {
            element.setAttribute("value", xmlSafe(node.getValue()));
        }
        for (GedcomNode child : node.getChildren()) {
            element.appendChild(writeNode(doc, child));
        }
        return element;
    }

    private static GedcomNode readNode(Element element, int level) throws IOException {
        String tag = element.getAttribute("tag");
        if (tag.isBlank()) {
            throw new ProblemException(Problem.CHRONICLE_LINE_WITHOUT_TAG);
        }
        String xref = element.getAttribute("xref");
        GedcomNode node = new GedcomNode(level, xref.isEmpty() ? null : xref, tag, element.getAttribute("value"));
        for (Element child : children(element, "node")) {
            node.addChild(readNode(child, level + 1));
        }
        return node;
    }

    /**
     * Removes control characters that are not allowed in XML 1.0 (otherwise the file could no
     * longer be read). Tab and line breaks are kept.
     */
    static String xmlSafe(String value) {
        StringBuilder out = null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean allowed = c >= 0x20 ? c != 0xFFFE && c != 0xFFFF : c == '\t' || c == '\n' || c == '\r';
            if (!allowed && out == null) {
                out = new StringBuilder(value.substring(0, i));
            } else if (allowed && out != null) {
                out.append(c);
            }
        }
        return out == null ? value : out.toString();
    }

    /** Parser without DTDs and external entities (protection against manipulated files). */
    private static DocumentBuilder secureBuilder() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder();
    }

    private static int parseVersion(String value) throws IOException {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new ProblemException(Problem.CHRONICLE_NO_VERSION);
        }
    }

    /** Relative value with four decimals (more precise than a pixel for usual image sizes). */
    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static Long parseSize(String value) {
        try {
            long size = Long.parseLong(value.trim());
            return size >= 0 ? size : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Seconds, with the spot if there is one: {@code 12.5} or {@code 12.5@0.4213,0.3102}. */
    private static String moment(MediaMoment moment) {
        String seconds = BigDecimal.valueOf(moment.time(), 3).stripTrailingZeros().toPlainString();
        return moment.isPositioned() ? seconds + "@" + format(moment.x()) + "," + format(moment.y()) : seconds;
    }

    /** Moments separated by spaces (see {@link #moment}); anything else is skipped. */
    private static List<MediaMoment> parseMoments(String value) {
        return Arrays.stream(value.trim().split("\\s+")).map(MOMENT::matcher).filter(Matcher::matches)
                .map(m -> new MediaMoment(new BigDecimal(m.group(1)).movePointRight(3).longValue(),
                        parseCoordinate(m.group(2)), parseCoordinate(m.group(3)))).toList();
    }

    private static int parseTurns(String value) {
        return value.matches("[1-3]") ? Integer.parseInt(value) : 0;
    }

    private static Double parseCoordinate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            double d = Double.parseDouble(value.trim());
            return Double.isFinite(d) ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Child elements with one of the names from all {@code container} elements, in document order. */
    private static List<Element> elements(Element root, String container, String... names) {
        return children(root, container).stream().flatMap(c -> children(c, names).stream()).toList();
    }

    private static List<Element> children(Element parent, String... names) {
        List<String> wanted = List.of(names);
        NodeList nodes = parent.getChildNodes();
        List<Element> result = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element e && wanted.contains(e.getTagName())) {
                result.add(e);
            }
        }
        return result;
    }
}
