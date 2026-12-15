package de.familytreeviewer.ui;

import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Verschiebbare und zoombare OpenStreetMap-Karte aus Kacheln ({@link TileCache}) mit
 * Markierungen. Ziehen verschiebt, Mausrad und Doppelklick zoomen an der Mausposition.
 * Die Markierungen zeigen mit der Mitte ihrer Unterkante auf den Ort.
 */
final class MapView extends Region {

    static final int MIN_ZOOM = 2;
    static final int MAX_ZOOM = 18;
    private static final double MAX_LATITUDE = 85.05112878;
    /** Mausrad-Weg für eine Zoomstufe (Touchpads liefern viele kleine Schritte). */
    private static final double SCROLL_STEP = 40;

    /** Eine Markierung; sie zeigt mit der Mitte ihrer Unterkante auf den Ort. */
    record Marker(Node node, double latitude, double longitude) {
    }

    /** Rand beim Einpassen, damit die Markierungen (oberhalb ihres Orts) ganz sichtbar sind. */
    private static final double FIT_MARGIN = 60;
    private static final double FIT_MARKER_HEIGHT = 110;

    private final Pane tiles = new Pane();
    private final Pane markerLayer = new Pane();
    private final VBox zoomButtons;
    private final Hyperlink attribution = new Hyperlink("© OpenStreetMap-Mitwirkende");
    private final Map<String, ImageView> shownTiles = new HashMap<>();
    private final List<Marker> markers = new ArrayList<>();

    private int zoom = 5;
    /** Mitte der Ansicht in Weltpixeln der aktuellen Zoomstufe. */
    private double centerX;
    private double centerY;
    private double dragX;
    private double dragY;
    private double scrollSum;
    /** Einpassen, sobald die Größe bekannt ist (beim Öffnen des Fensters). */
    private List<Marker> pendingFit;
    private int pendingFitMaxZoom;

    MapView() {
        Styles.style(this, "map-view");
        tiles.setManaged(false);
        tiles.setMouseTransparent(true);
        markerLayer.setManaged(false);
        markerLayer.setPickOnBounds(false);

        Button plus = zoomButton("+", "Vergrößern", 1);
        Button minus = zoomButton("−", "Verkleinern", -1);
        zoomButtons = new VBox(4, plus, minus);
        zoomButtons.setManaged(false);
        Styles.style(attribution, "map-attribution");
        attribution.setManaged(false);
        attribution.setOnAction(e -> Browser.open("https://www.openstreetmap.org/copyright"));
        attribution.setTooltip(new Tooltip("Kartendaten: OpenStreetMap, Lizenz ODbL"));
        getChildren().addAll(tiles, markerLayer, zoomButtons, attribution);

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        centerOn(51.0, 10.0, 5); // Mitteleuropa, bis es etwas zu zeigen gibt
        setCursor(Cursor.OPEN_HAND);
        addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            dragX = e.getX();
            dragY = e.getY();
            setCursor(Cursor.CLOSED_HAND);
        });
        addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            centerX -= e.getX() - dragX;
            centerY -= e.getY() - dragY;
            dragX = e.getX();
            dragY = e.getY();
            redraw();
        });
        addEventHandler(MouseEvent.MOUSE_RELEASED, e -> setCursor(Cursor.OPEN_HAND));
        addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                zoomAt(1, e.getX(), e.getY());
            }
        });
        addEventHandler(ScrollEvent.SCROLL, e -> {
            scrollSum += e.getDeltaY();
            if (Math.abs(scrollSum) >= SCROLL_STEP) {
                zoomAt(scrollSum > 0 ? 1 : -1, e.getX(), e.getY());
                scrollSum = 0;
            }
            e.consume();
        });
    }

    /** Zeigt den Ort in der Mitte, in der angegebenen Zoomstufe. */
    void centerOn(double latitude, double longitude, int zoomLevel) {
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoomLevel));
        centerX = worldX(longitude, zoom);
        centerY = worldY(latitude, zoom);
        clearTiles();
        redraw();
    }

    int getZoom() {
        return zoom;
    }

    /** Ersetzt die Markierungen; spätere liegen über früheren. */
    void setMarkers(List<Marker> newMarkers) {
        markers.clear();
        markers.addAll(newMarkers);
        markerLayer.getChildren().setAll(newMarkers.stream().map(Marker::node).toList());
        redraw();
    }

    /** Verschiebt die Karte so, dass der Ort in der Mitte liegt; die Zoomstufe bleibt. */
    void panTo(double latitude, double longitude) {
        centerX = worldX(longitude, zoom);
        centerY = worldY(latitude, zoom);
        redraw();
    }

    /** Größte Zoomstufe (höchstens {@code maxZoom}), in der alle Markierungen zu sehen sind. */
    void fit(List<Marker> toFit, int maxZoom) {
        if (toFit.isEmpty()) {
            return;
        }
        if (getWidth() <= 0 || getHeight() <= 0) {
            pendingFit = List.copyOf(toFit);
            pendingFitMaxZoom = maxZoom;
            return;
        }
        pendingFit = null;
        double minLat = toFit.stream().mapToDouble(Marker::latitude).min().orElse(0);
        double maxLat = toFit.stream().mapToDouble(Marker::latitude).max().orElse(0);
        double minLon = toFit.stream().mapToDouble(Marker::longitude).min().orElse(0);
        double maxLon = toFit.stream().mapToDouble(Marker::longitude).max().orElse(0);
        int best = MIN_ZOOM;
        for (int z = maxZoom; z >= MIN_ZOOM; z--) {
            double w = worldX(maxLon, z) - worldX(minLon, z);
            double h = worldY(minLat, z) - worldY(maxLat, z);
            if (w + 2 * FIT_MARGIN <= getWidth() && h + FIT_MARKER_HEIGHT + 2 * FIT_MARGIN <= getHeight()) {
                best = z;
                break;
            }
        }
        zoom = best;
        centerX = (worldX(minLon, zoom) + worldX(maxLon, zoom)) / 2;
        // etwas nach oben, weil die Markierungen über ihrem Ort stehen
        centerY = (worldY(maxLat, zoom) + worldY(minLat, zoom)) / 2 - FIT_MARKER_HEIGHT / 2;
        clearTiles();
        redraw();
    }

    @Override
    protected void layoutChildren() {
        zoomButtons.autosize();
        zoomButtons.relocate(10, 10);
        attribution.autosize();
        attribution.relocate(getWidth() - attribution.getWidth(), getHeight() - attribution.getHeight());
        if (pendingFit != null && getWidth() > 0 && getHeight() > 0) {
            fit(pendingFit, pendingFitMaxZoom);
        }
        redraw();
    }

    private Button zoomButton(String text, String tooltip, int step) {
        Button button = new Button(text);
        Styles.style(button, "map-zoom-button");
        button.setTooltip(new Tooltip(tooltip));
        button.setFocusTraversable(false);
        button.setOnAction(e -> zoomAt(step, getWidth() / 2, getHeight() / 2));
        // Klicks auf die Knöpfe sollen die Karte nicht verschieben oder (per Doppelklick) zoomen
        button.addEventHandler(MouseEvent.MOUSE_PRESSED, MouseEvent::consume);
        button.addEventHandler(MouseEvent.MOUSE_DRAGGED, MouseEvent::consume);
        button.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);
        return button;
    }

    private void zoomAt(int step, double mouseX, double mouseY) {
        int newZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom + step));
        if (newZoom == zoom) {
            return;
        }
        double factor = Math.pow(2, newZoom - zoom);
        double offsetX = mouseX - getWidth() / 2;
        double offsetY = mouseY - getHeight() / 2;
        centerX = (centerX + offsetX) * factor - offsetX;
        centerY = (centerY + offsetY) * factor - offsetY;
        zoom = newZoom;
        clearTiles();
        redraw();
    }

    private void clearTiles() {
        shownTiles.clear();
        tiles.getChildren().clear();
    }

    /** Legt die sichtbaren Kacheln und die Markierungen neu an ihre Stellen. */
    private void redraw() {
        double width = getWidth();
        double height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        int count = 1 << zoom;
        double worldSize = (double) count * TileCache.TILE_SIZE;
        // nicht über Nord- und Südrand hinaus verschieben; links/rechts wiederholt sich die Welt
        centerY = worldSize <= height ? worldSize / 2
                : Math.max(height / 2, Math.min(worldSize - height / 2, centerY));
        centerX = ((centerX % worldSize) + worldSize) % worldSize;
        double left = Math.round(centerX - width / 2);
        double top = Math.round(centerY - height / 2);

        int firstX = (int) Math.floor(left / TileCache.TILE_SIZE);
        int lastX = (int) Math.floor((left + width) / TileCache.TILE_SIZE);
        int firstY = Math.max(0, (int) Math.floor(top / TileCache.TILE_SIZE));
        int lastY = Math.min(count - 1, (int) Math.floor((top + height) / TileCache.TILE_SIZE));
        Set<String> needed = new HashSet<>();
        for (int tx = firstX; tx <= lastX; tx++) {
            for (int ty = firstY; ty <= lastY; ty++) {
                String key = tx + "/" + ty;
                needed.add(key);
                ImageView view = shownTiles.get(key);
                if (view == null) {
                    view = new ImageView();
                    shownTiles.put(key, view);
                    tiles.getChildren().add(view);
                }
                if (view.getImage() == null) {
                    // Geladene Kacheln holt das nächste Neuzeichnen aus dem Speicher: so kommen sie
                    // auch an, wenn die Ansicht inzwischen neu aufgebaut wurde.
                    int x = Math.floorMod(tx, count);
                    Image image = TileCache.cached(zoom, x, ty);
                    if (image != null) {
                        view.setImage(image);
                    } else {
                        TileCache.load(zoom, x, ty, loaded -> redraw());
                    }
                }
                view.relocate(tx * TileCache.TILE_SIZE - left, ty * TileCache.TILE_SIZE - top);
            }
        }
        shownTiles.entrySet().removeIf(entry -> {
            if (needed.contains(entry.getKey())) {
                return false;
            }
            tiles.getChildren().remove(entry.getValue());
            return true;
        });

        for (Marker marker : markers) {
            double x = worldX(marker.longitude(), zoom) - left;
            // die Kopie der Welt nehmen, die der Ansicht am nächsten liegt
            x -= Math.round((x - width / 2) / worldSize) * worldSize;
            double y = worldY(marker.latitude(), zoom) - top;
            Node node = marker.node();
            node.autosize();
            node.relocate(Math.round(x - node.getLayoutBounds().getWidth() / 2),
                    Math.round(y - node.getLayoutBounds().getHeight()));
        }
    }

    private static double worldX(double longitude, int zoom) {
        return (longitude + 180) / 360 * TileCache.TILE_SIZE * (1 << zoom);
    }

    private static double worldY(double latitude, int zoom) {
        double lat = Math.toRadians(Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, latitude)));
        double y = (1 - Math.log(Math.tan(lat) + 1 / Math.cos(lat)) / Math.PI) / 2;
        return y * TileCache.TILE_SIZE * (1 << zoom);
    }

    @Override
    protected double computePrefWidth(double height) {
        return 800;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 600;
    }

    @Override
    protected double computeMinWidth(double height) {
        return 200;
    }

    @Override
    protected double computeMinHeight(double width) {
        return 150;
    }
}
