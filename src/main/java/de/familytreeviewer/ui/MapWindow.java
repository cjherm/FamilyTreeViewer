package de.familytreeviewer.ui;

import de.familytreeviewer.model.Coordinates;
import de.familytreeviewer.model.Event;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Karte (OpenStreetMap) im eigenen Fenster mit den Geburtsorten aller Personen. Jede
 * Markierung besteht aus den Porträts der dort Geborenen und einem Pfeil auf den Ort; die im
 * Hauptfenster gewählte Person ist hervorgehoben, ein Klick auf ein Porträt wählt die Person.
 * Ein in der Personenansicht angeklickter anderer Ort (z. B. Heirat) erscheint zusätzlich.
 * <p>
 * Orte ohne Koordinaten werden über {@link Geocoder} gesucht (eine Anfrage pro Sekunde); die
 * gefundenen werden am Ende zusammen über {@code onCoordinates} in der Chronik gespeichert
 * (ein Rückgängig-Schritt) und danach nie wieder gesucht.
 */
class MapWindow {

    /** Zoomstufe für einen einzelnen Ort (etwa Stadtgröße), auch Obergrenze beim Einpassen. */
    private static final int PLACE_ZOOM = 11;
    private static final double PORTRAIT_HEIGHT = 56;
    /** Höchstens so viele Porträts je Markierung, dann „+n“. */
    private static final int MAX_PORTRAITS = 3;
    private static final int MAX_TOOLTIP_NAMES = 15;
    private static final String BIRTH = "Geburt";

    /** Personen, die am selben Ort geboren sind. */
    private record Group(String place, Coordinates point, List<Person> persons) {
    }

    private final Stage stage = new Stage();
    private final MapView map = new MapView();
    private final Label status = new Label();
    private final FamilyTree tree;
    private final ImageActions images;
    private final Consumer<Person> jumpTo;
    private final Consumer<Map<String, Coordinates>> onCoordinates;

    private Person person;
    /** Zusätzlich gezeigter Ort (nicht der Geburtsort), z. B. „Heirat“; sonst {@code null}. */
    private String focusWhat;
    private Event focusEvent;

    /** In dieser Sitzung gefundene Koordinaten (bis sie in der Chronik stehen). */
    private final Map<String, Coordinates> found = new HashMap<>();
    private final Set<String> notFound = new HashSet<>();
    private boolean offline;
    private int searchTotal;
    private int searchDone;
    /** Nach dem Öffnen einpassen, sobald es Markierungen gibt. */
    private boolean fitPending;
    /** Ort, der nach erfolgreicher Suche in die Mitte soll. */
    private String centerWhenFound;

    /**
     * @param jumpTo        wählt eine Person im Hauptfenster
     * @param onCoordinates speichert gefundene Koordinaten (Ort → Koordinaten)
     */
    MapWindow(Window owner, FamilyTree tree, ImageActions images, Consumer<Person> jumpTo,
              Consumer<Map<String, Coordinates>> onCoordinates) {
        this.tree = tree;
        this.images = images;
        this.jumpTo = jumpTo;
        this.onCoordinates = onCoordinates;
        stage.initOwner(owner);
        stage.setTitle("Karte");

        Button close = new Button("Schließen");
        close.setCancelButton(true);
        close.setOnAction(e -> stage.close());
        status.setWrapText(true);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bottom = new HBox(10, status, spacer, close);
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.setPadding(new Insets(10));

        stage.setScene(new Scene(new BorderPane(map, null, null, bottom, null), 900, 700));
    }

    /** Öffnet das Fenster (bzw. holt es nach vorn) mit allen Geburtsorten im Blick. */
    void show(Person person) {
        stage.show();
        stage.toFront();
        this.person = person;
        focusWhat = null;
        focusEvent = null;
        offline = false; // beim Öffnen erneut versuchen
        fitPending = true;
        rebuild();
        fitAll();
    }

    /** Zeigt einen bestimmten Ort der Person in der Mitte, z. B. den Heiratsort. */
    void showPlace(Person person, String what, Event event) {
        stage.show();
        stage.toFront();
        this.person = person;
        fitPending = false;
        boolean birth = BIRTH.equals(what);
        focusWhat = birth ? null : what;
        focusEvent = birth ? null : event;
        rebuild();
        Coordinates point = coordinates(event);
        if (point != null) {
            map.centerOn(point.latitude(), point.longitude(), Math.max(map.getZoom(), PLACE_ZOOM));
        } else {
            centerWhenFound = event.place().trim();
        }
    }

    /** Folgt der im Hauptfenster gewählten Person: hervorheben und zu ihrem Geburtsort schieben. */
    void update(Person person) {
        if (person == this.person) {
            refresh();
            return;
        }
        this.person = person;
        focusWhat = null;
        focusEvent = null;
        rebuild();
        Coordinates point = person == null ? null : coordinates(person.getBirth());
        if (point != null && !fitPending) {
            map.panTo(point.latitude(), point.longitude());
        }
    }

    boolean isShowing() {
        return stage.isShowing();
    }

    /** Nach Änderungen: Markierungen neu aufbauen, ohne die Kartenansicht zu verschieben. */
    void refresh() {
        rebuild();
    }

    // --- Markierungen ----------------------------------------------------------------

    private void rebuild() {
        Map<String, Group> groups = new LinkedHashMap<>();
        Set<String> missing = new LinkedHashSet<>();
        for (Person p : tree.getPersons()) {
            String place = place(p.getBirth());
            if (place == null) {
                continue;
            }
            Coordinates point = coordinates(p.getBirth());
            if (point == null) {
                if (!notFound.contains(place)) {
                    missing.add(place);
                }
                continue;
            }
            String key = point.latitude() + "," + point.longitude();
            groups.computeIfAbsent(key, k -> new Group(place, point, new ArrayList<>())).persons().add(p);
        }
        String focusPlace = focusEvent == null ? null : place(focusEvent);
        if (focusPlace != null && coordinates(focusEvent) == null && !notFound.contains(focusPlace)) {
            missing.add(focusPlace);
        }

        List<MapView.Marker> markers = new ArrayList<>();
        Group selected = null;
        for (Group group : groups.values()) {
            if (group.persons().contains(person) && focusEvent == null) {
                selected = group;
            } else {
                markers.add(marker(group, false));
            }
        }
        if (selected != null) {
            selected.persons().remove(person);
            selected.persons().add(0, person); // die gewählte Person zuerst
            markers.add(marker(selected, true)); // zuletzt = obenauf
        }
        Coordinates focusPoint = focusEvent == null ? null : coordinates(focusEvent);
        if (focusPoint != null) {
            markers.add(marker(new Group(focusPlace + " (" + focusWhat + ")", focusPoint, List.of(person)), true));
        }
        map.setMarkers(markers);
        int shown = groups.values().stream().mapToInt(g -> g.persons().size()).sum();
        updateStatus(shown);

        if (!missing.isEmpty() && searchDone == searchTotal && !offline) {
            search(new ArrayList<>(missing));
        }
    }

    /** Porträts der Personen (höchstens drei, dann „+n“) mit Rahmen, darunter der Pfeil. */
    private MapView.Marker marker(Group group, boolean selected) {
        HBox portraits = new HBox(3);
        List<Person> persons = group.persons();
        for (Person p : persons.subList(0, Math.min(MAX_PORTRAITS, persons.size()))) {
            StackPane portrait = new StackPane(images.plainPortrait(p, PORTRAIT_HEIGHT));
            portrait.setCursor(Cursor.HAND);
            Tooltip.install(portrait, new Tooltip(PersonFormat.nameWithLifespan(p) + "\nGeburtsort: " + group.place()));
            portrait.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                    jumpTo.accept(p);
                    e.consume();
                }
            });
            portraits.getChildren().add(portrait);
        }
        if (persons.size() > MAX_PORTRAITS) {
            Label more = Styles.style(new Label("+" + (persons.size() - MAX_PORTRAITS)), "map-marker-more");
            more.setMaxHeight(Double.MAX_VALUE);
            portraits.getChildren().add(more);
        }
        StackPane frame = new StackPane(portraits);
        Styles.style(frame, "map-marker");
        Polygon arrow = new Polygon(0, 0, 18, 0, 9, 14);
        Styles.style(arrow, "map-marker-arrow");
        if (selected) {
            frame.getStyleClass().add("selected");
            arrow.getStyleClass().add("selected");
        }
        String names = persons.stream().limit(MAX_TOOLTIP_NAMES).map(Person::getFullName)
                .collect(Collectors.joining("\n"));
        if (persons.size() > MAX_TOOLTIP_NAMES) {
            names += "\n… und " + (persons.size() - MAX_TOOLTIP_NAMES) + " weitere";
        }
        Tooltip.install(frame, new Tooltip(group.place() + "\n" + names));
        VBox node = new VBox(frame, arrow);
        node.setAlignment(Pos.TOP_CENTER);
        node.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return new MapView.Marker(node, group.point().latitude(), group.point().longitude());
    }

    private void fitAll() {
        List<MapView.Marker> all = new ArrayList<>();
        for (Person p : tree.getPersons()) {
            Coordinates point = coordinates(p.getBirth());
            if (point != null) {
                all.add(new MapView.Marker(null, point.latitude(), point.longitude()));
            }
        }
        if (!all.isEmpty()) {
            map.fit(all, PLACE_ZOOM);
            fitPending = false;
        }
    }

    private void updateStatus(int shown) {
        List<String> parts = new ArrayList<>();
        if (focusEvent != null) {
            parts.add(focusWhat + " von " + person.getFullName() + ": " + focusEvent.place());
        } else if (person != null) {
            String place = place(person.getBirth());
            parts.add(place == null ? "Für " + person.getFullName() + " ist kein Geburtsort eingetragen."
                    : "Geburtsort von " + person.getFullName() + ": " + place);
        }
        parts.add(Styles.count(shown, "Person", "Personen") + " auf der Karte");
        if (searchDone < searchTotal) {
            parts.add("Suche Orte … " + searchDone + " von " + searchTotal);
        }
        if (offline) {
            parts.add("Kartendienst nicht erreichbar");
        }
        if (!notFound.isEmpty()) {
            parts.add(Styles.count(notFound.size(), "Ort", "Orte") + " nicht gefunden");
        }
        status.setText(String.join(" · ", parts));
        status.setTooltip(notFound.isEmpty() ? null
                : new Tooltip("Nicht gefunden:\n" + String.join("\n", notFound)));
    }

    // --- Ortssuche -------------------------------------------------------------------

    /** Sucht alle Orte nacheinander; die gefundenen werden am Ende zusammen gespeichert. */
    private void search(List<String> places) {
        searchTotal = places.size();
        searchDone = 0;
        Map<String, Coordinates> results = new HashMap<>();
        for (String place : places) {
            Geocoder.find(place).whenComplete((point, error) -> Platform.runLater(() -> {
                searchDone++;
                if (error != null) {
                    offline = true;
                } else if (point.isPresent()) {
                    found.put(place, point.get());
                    results.put(place, point.get());
                } else {
                    notFound.add(place);
                }
                if (searchDone == searchTotal) {
                    finishSearch(results);
                } else {
                    rebuild();
                }
            }));
        }
    }

    private void finishSearch(Map<String, Coordinates> results) {
        rebuild();
        if (fitPending) {
            fitAll();
        }
        if (centerWhenFound != null) {
            Coordinates point = found.get(centerWhenFound);
            if (point != null) {
                map.centerOn(point.latitude(), point.longitude(), Math.max(map.getZoom(), PLACE_ZOOM));
            }
            centerWhenFound = null;
        }
        if (!results.isEmpty()) {
            onCoordinates.accept(results); // ein Rückgängig-Schritt für alle Orte
        }
    }

    // --- Hilfen ----------------------------------------------------------------------

    private static String place(Event event) {
        return event == null || event.place() == null || event.place().isBlank() ? null : event.place().trim();
    }

    /** Koordinaten aus der Chronik, sonst die in dieser Sitzung gefundenen. */
    private Coordinates coordinates(Event event) {
        if (event == null) {
            return null;
        }
        if (event.hasCoordinates()) {
            return new Coordinates(event.latitude(), event.longitude());
        }
        String place = place(event);
        return place == null ? null : found.get(place);
    }
}
