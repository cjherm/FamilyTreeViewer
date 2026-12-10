package de.familytreeviewer.chronik;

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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Liest und schreibt {@code chronik.xml}.
 *
 * <pre>{@code
 * <chronik version="1">
 *   <images>
 *     <image file="media/3f2a.jpg" title="Hochzeit 1946">
 *       <tag person="@I1@" x="0.4213" y="0.3102"/>   <!-- markierte Stelle (relativ 0..1) -->
 *       <tag person="@I2@"/>                          <!-- verknüpft, ohne Stelle -->
 *     </image>
 *   </images>
 *     <media file="media/91c0.mp4" title="Goldene Hochzeit">   <!-- ab Formatversion 3: Audio/Video -->
 *       <tag person="@I1@"/>                          <!-- kommt vor (nie mit Stelle) -->
 *     </media>
 *   </images>
 *   <portraits>                                       <!-- ab Formatversion 2 -->
 *     <portrait person="@I1@" image="media/3f2a.jpg" x="0.4213" y="0.3102" size="0.2500"/>
 *   </portraits>
 * </chronik>
 * }</pre>
 * Geschrieben wird die kleinste passende Version: 3 nur mit Audio/Video, 2 nur mit Porträts,
 * sonst 1. So bleiben Chroniken für ältere Programmversionen lesbar, solange es geht.
 */
public final class ChronikXml {

    private ChronikXml() {
    }

    public static ChronikData read(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return read(in);
        }
    }

    public static ChronikData read(InputStream in) throws IOException {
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
        return data;
    }

    public static void write(ChronikData data, Path file) throws IOException {
        try (OutputStream out = Files.newOutputStream(file)) {
            write(data, out);
        }
    }

    public static void write(ChronikData data, OutputStream out) throws IOException {
        try {
            Document doc = secureBuilder().newDocument();
            Element root = doc.createElement("chronik");
            boolean media = data.getImages().stream().anyMatch(i -> !i.isImage());
            int version = media ? ChronikData.FORMAT_VERSION_WITH_MEDIA
                    : !data.getPortraits().isEmpty() ? ChronikData.FORMAT_VERSION_WITH_PORTRAITS
                    : ChronikData.FORMAT_VERSION_WITHOUT_PORTRAITS;
            root.setAttribute("version", String.valueOf(version));
            doc.appendChild(root);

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
