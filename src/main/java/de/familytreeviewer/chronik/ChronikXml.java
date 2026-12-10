package de.familytreeviewer.chronik;

import de.familytreeviewer.gedcom.GedcomNode;
import de.familytreeviewer.model.ChronikData;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.ImageTag;
import de.familytreeviewer.model.Portrait;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Liest und schreibt {@code chronik.xml}: Stammbaum, Medien mit Personen und Porträts.
 *
 * <pre>{@code
 * <chronik version="4">
 *   <stammbaum>                                       <!-- ab Formatversion 4 -->
 *     <node tag="HEAD">
 *       <node tag="CHAR" value="UTF-8"/>
 *     </node>
 *     <node xref="@I1@" tag="INDI">                   <!-- GEDCOM-Struktur, Zeile für Zeile -->
 *       <node tag="NAME" value="Heinrich /Müller/"/>
 *     </node>
 *   </stammbaum>
 *   <images>
 *     <image file="media/3f2a.jpg" title="Hochzeit 1946">
 *       <tag person="@I1@" x="0.4213" y="0.3102"/>   <!-- markierte Stelle (relativ 0..1) -->
 *       <tag person="@I2@"/>                          <!-- verknüpft, ohne Stelle -->
 *     </image>
 *     <media file="media/91c0.mp4" title="Goldene Hochzeit">   <!-- ab Formatversion 3: Audio/Video -->
 *       <tag person="@I1@"/>                          <!-- kommt vor (nie mit Stelle) -->
 *     </media>
 *   </images>
 *   <portraits>                                       <!-- ab Formatversion 2 -->
 *     <portrait person="@I1@" image="media/3f2a.jpg" x="0.4213" y="0.3102" size="0.2500"/>
 *   </portraits>
 * </chronik>
 * }</pre>
 * Der Stammbaum wird als Abbild der GEDCOM-Zeilen gespeichert, damit auch Angaben erhalten
 * bleiben, die das Programm selbst nicht auswertet. Bis Formatversion 3 lag er als
 * {@code stammbaum.ged} neben {@code chronik.xml}; dann fehlt {@code <stammbaum>} hier.
 */
public final class ChronikXml {

    /**
     * Inhalt von {@code chronik.xml}.
     *
     * @param records Stammbaum, oder {@code null} bei älteren Chroniken (Formatversion bis 3)
     */
    public record Content(List<GedcomNode> records, ChronikData data) {
    }

    private ChronikXml() {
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
            throw new IOException("chronik.xml ist ungültig: " + e.getMessage(), e);
        }
        Element root = doc.getDocumentElement();
        if (!root.getTagName().equals("chronik")) {
            throw new IOException("chronik.xml ist ungültig: Wurzelelement <chronik> fehlt.");
        }
        int version = parseVersion(root.getAttribute("version"));
        if (version > ChronikData.FORMAT_VERSION) {
            throw new IOException("Die Chronik wurde mit einer neueren Programmversion erstellt "
                    + "(Formatversion " + version + ").");
        }

        List<GedcomNode> records = null;
        List<Element> trees = children(root, "stammbaum");
        if (!trees.isEmpty()) {
            records = new ArrayList<>();
            for (Element record : children(trees.get(0), "node")) {
                records.add(readNode(record, 0));
            }
        }

        ChronikData data = new ChronikData();
        for (Element image : elements(root, "images", "image", "media")) {
            String file = image.getAttribute("file");
            if (file.isBlank() || data.getImage(file) != null) {
                continue;
            }
            List<ImageTag> tags = new ArrayList<>();
            for (Element tag : children(image, "tag")) {
                String person = tag.getAttribute("person");
                if (person.isBlank()) {
                    continue;
                }
                // Bei Audio/Video gibt es keine Stelle, nur „kommt vor“.
                boolean spot = image.getTagName().equals("image");
                Double x = spot ? parseCoordinate(tag.getAttribute("x")) : null;
                Double y = spot ? parseCoordinate(tag.getAttribute("y")) : null;
                tags.add(x != null && y != null ? new ImageTag(person, x, y) : ImageTag.withoutPosition(person));
            }
            String title = image.getAttribute("title");
            data.addImage(new ChronikImage(file, title.isEmpty() ? null : title, tags));
        }
        for (Element portrait : elements(root, "portraits", "portrait")) {
            String person = portrait.getAttribute("person");
            String file = portrait.getAttribute("image");
            Double x = parseCoordinate(portrait.getAttribute("x"));
            Double y = parseCoordinate(portrait.getAttribute("y"));
            Double size = parseCoordinate(portrait.getAttribute("size"));
            // Unvollständige Einträge und Porträts zu fehlenden Bildern werden übergangen.
            ChronikImage source = data.getImage(file);
            if (!person.isBlank() && source != null && source.isImage() && x != null && y != null && size != null) {
                data.setPortrait(new Portrait(person, file, x, y, size));
            }
        }
        return new Content(records, data);
    }

    /**
     * Schreibt erst in eine temporäre Datei und ersetzt {@code file} dann in einem Schritt,
     * damit bei einem Absturz während des Schreibens keine halbe Datei übrig bleibt.
     */
    public static void write(List<GedcomNode> records, ChronikData data, Path file) throws IOException {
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

    /** @param records Stammbaum, oder {@code null} für eine Datei ohne {@code <stammbaum>} */
    public static void write(List<GedcomNode> records, ChronikData data, OutputStream out) throws IOException {
        try {
            Document doc = secureBuilder().newDocument();
            Element root = doc.createElement("chronik");
            root.setAttribute("version", String.valueOf(ChronikData.FORMAT_VERSION));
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
            for (ChronikImage image : data.getImages()) {
                Element element = doc.createElement(image.isImage() ? "image" : "media");
                element.setAttribute("file", image.file());
                if (image.title() != null) {
                    element.setAttribute("title", image.title());
                }
                for (ImageTag tag : image.tags()) {
                    Element t = doc.createElement("tag");
                    t.setAttribute("person", tag.personId());
                    if (tag.isPositioned() && image.isImage()) {
                        t.setAttribute("x", format(tag.x()));
                        t.setAttribute("y", format(tag.y()));
                    }
                    element.appendChild(t);
                }
                images.appendChild(element);
            }
            if (!data.getPortraits().isEmpty()) {
                Element portraits = doc.createElement("portraits");
                root.appendChild(portraits);
                for (Portrait portrait : data.getPortraits()) {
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
            throw new IOException("chronik.xml konnte nicht geschrieben werden: " + e.getMessage(), e);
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
            throw new IOException("chronik.xml ist ungültig: Stammbaum-Zeile ohne Tag.");
        }
        String xref = element.getAttribute("xref");
        GedcomNode node = new GedcomNode(level, xref.isEmpty() ? null : xref, tag, element.getAttribute("value"));
        for (Element child : children(element, "node")) {
            node.addChild(readNode(child, level + 1));
        }
        return node;
    }

    /**
     * Entfernt Steuerzeichen, die in XML 1.0 nicht erlaubt sind (sonst wäre die Datei nicht
     * mehr lesbar). Tabulator und Zeilenumbruch bleiben erhalten.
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

    /** Parser ohne DTDs und externe Entitäten (Schutz vor manipulierten Dateien). */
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
            throw new IOException("chronik.xml ist ungültig: Formatversion fehlt.");
        }
    }

    /** Relative Angabe mit vier Nachkommastellen (genauer als ein Pixel bei üblichen Bildgrößen). */
    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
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

    /** Kindelemente mit einem der Namen aus allen {@code container}-Elementen, in Dokumentreihenfolge. */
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
