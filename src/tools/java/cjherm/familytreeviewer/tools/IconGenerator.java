package cjherm.familytreeviewer.tools;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates the application's icon files from {@code packaging/icon.svg}:
 * PNGs in several sizes (windows, taskbar) and an {@code .ico} (for the {@code .exe}).
 * <p>
 * Only run via {@code gradle generateIcons} when the icon changes; the generated files are
 * committed. The SVG is drawn with JavaFX; only the part of SVG the icons need is supported
 * ({@code rect}, {@code path}, {@code g} with
 * {@code translate}/{@code rotate}/{@code scale}).
 * <p>
 * Usage: {@code IconGenerator <icon.svg> <png-folder> <icon.ico>}, or only an
 * {@code .ico} (e.g. the file icon): {@code IconGenerator <icon.svg> <icon.ico>}
 */
public final class IconGenerator {

    /** Sizes for PNGs and .ico (Windows: 16/24/32/48 for title bar and taskbar, 256 for Explorer). */
    static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256};
    private static final double VIEWBOX = 256;

    /** A transformation, e.g. {@code translate(10 20)}, {@code rotate(-50)} or {@code scale(0.85)}. */
    private static final Pattern TRANSFORM = Pattern.compile("(translate|rotate|scale)\\(([^)]*)\\)");

    private IconGenerator() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 && args.length != 3) {
            throw new IllegalArgumentException(
                    "Aufruf: IconGenerator <icon.svg> [<png-ordner>] <icon.ico>");
        }
        Path svg = Path.of(args[0]);
        Path pngDir = args.length == 3 ? Path.of(args[1]) : null;
        Path ico = Path.of(args[args.length - 1]);

        CompletableFuture<List<byte[]>> result = new CompletableFuture<>();
        Platform.startup(() -> {
            try {
                Group icon = parse(svg);
                List<byte[]> pngs = new ArrayList<>();
                for (int size : SIZES) {
                    pngs.add(render(icon, size));
                }
                result.complete(pngs);
            } catch (Exception e) {
                result.completeExceptionally(e);
            }
        });
        List<byte[]> pngs;
        try {
            pngs = result.get();
        } finally {
            Platform.exit();
        }

        if (pngDir != null) {
            Files.createDirectories(pngDir);
            for (int i = 0; i < SIZES.length; i++) {
                Files.write(pngDir.resolve("icon-" + SIZES[i] + ".png"), pngs.get(i));
            }
        }
        Files.createDirectories(ico.toAbsolutePath().getParent());
        Files.write(ico, ico(pngs));
        System.out.println("Icons erzeugt: " + (pngDir != null ? pngDir + ", " : "") + ico);
    }

    // --- Reading SVG ------------------------------------------------------------------

    private static Group parse(Path svg) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Element root = factory.newDocumentBuilder().parse(svg.toFile()).getDocumentElement();
        Group group = new Group();
        addChildren(root, group);
        return group;
    }

    private static void addChildren(Element parent, Group target) {
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i) instanceof Element e) {
                Node node = switch (e.getTagName()) {
                    case "g" -> group(e);
                    case "path" -> style(new SVGPath(), e);
                    case "rect" -> rect(e);
                    default -> throw new IllegalArgumentException("Nicht unterstütztes SVG-Element: " + e.getTagName());
                };
                target.getChildren().add(node);
            }
        }
    }

    private static Group group(Element e) {
        Group group = new Group();
        String transform = e.getAttribute("transform");
        // in the order of the attribute (outside to inside), like the list in JavaFX
        Matcher m = TRANSFORM.matcher(transform);
        while (m.find()) {
            String[] v = m.group(2).trim().split("[\\s,]+");
            double a = Double.parseDouble(v[0]);
            double b = v.length > 1 ? Double.parseDouble(v[1]) : (m.group(1).equals("scale") ? a : 0);
            group.getTransforms().add(switch (m.group(1)) {
                case "translate" -> new Translate(a, b);
                case "rotate" -> new Rotate(a, 0, 0);
                default -> new Scale(a, b, 0, 0);
            });
        }
        addChildren(e, group);
        return group;
    }

    private static Shape rect(Element e) {
        Rectangle rect = new Rectangle(number(e, "x"), number(e, "y"), number(e, "width"), number(e, "height"));
        rect.setArcWidth(2 * number(e, "rx"));
        rect.setArcHeight(2 * number(e, "rx"));
        return style(rect, e);
    }

    private static Shape style(Shape shape, Element e) {
        if (shape instanceof SVGPath path) {
            path.setContent(e.getAttribute("d"));
        }
        String fill = e.getAttribute("fill");
        // SVG: black without a fill attribute, "none" = no fill
        shape.setFill(fill.isEmpty() ? Color.BLACK : fill.equals("none") ? null : Color.web(fill));
        String stroke = e.getAttribute("stroke");
        shape.setStroke(stroke.isEmpty() || stroke.equals("none") ? null : Color.web(stroke));
        shape.setStrokeWidth(e.hasAttribute("stroke-width") ? number(e, "stroke-width") : 1);
        shape.setStrokeLineCap(switch (e.getAttribute("stroke-linecap")) {
            case "round" -> StrokeLineCap.ROUND;
            case "square" -> StrokeLineCap.SQUARE;
            default -> StrokeLineCap.BUTT;
        });
        shape.setStrokeLineJoin(switch (e.getAttribute("stroke-linejoin")) {
            case "round" -> StrokeLineJoin.ROUND;
            case "bevel" -> StrokeLineJoin.BEVEL;
            default -> StrokeLineJoin.MITER;
        });
        return shape;
    }

    private static double number(Element e, String attribute) {
        String value = e.getAttribute(attribute);
        return value.isEmpty() ? 0 : Double.parseDouble(value);
    }

    // --- Drawing ------------------------------------------------------------------

    /** Draws the icon at the given size (vectors, not scaled down) as a PNG. */
    private static byte[] render(Group icon, int size) throws IOException {
        Group scaled = new Group(icon);
        scaled.getTransforms().setAll(new Scale(size / VIEWBOX, size / VIEWBOX));
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        params.setViewport(new Rectangle2D(0, 0, size, size));
        WritableImage image = scaled.snapshot(params, new WritableImage(size, size));
        scaled.getChildren().clear(); // release the icon again for the next size

        BufferedImage buffered = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                buffered.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(buffered, "png", out);
        return out.toByteArray();
    }

    // --- .ico ---------------------------------------------------------------------

    /** .ico with PNG entries (supported by Windows from Vista on in all sizes). */
    static byte[] ico(List<byte[]> pngs) {
        int headerSize = 6 + 16 * pngs.size();
        int total = headerSize + pngs.stream().mapToInt(p -> p.length).sum();
        ByteBuffer buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0);            // reserved
        buffer.putShort((short) 1);            // type: icon
        buffer.putShort((short) pngs.size());
        int offset = headerSize;
        for (int i = 0; i < pngs.size(); i++) {
            int size = SIZES[i];
            buffer.put((byte) (size >= 256 ? 0 : size)); // 0 means 256
            buffer.put((byte) (size >= 256 ? 0 : size));
            buffer.put((byte) 0);              // no palette
            buffer.put((byte) 0);              // reserved
            buffer.putShort((short) 1);        // colour planes
            buffer.putShort((short) 32);       // bits per pixel
            buffer.putInt(pngs.get(i).length);
            buffer.putInt(offset);
            offset += pngs.get(i).length;
        }
        pngs.forEach(buffer::put);
        return buffer.array();
    }
}
