package cjherm.familytreeviewer.ui.map;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.map.Geocoder;
import cjherm.familytreeviewer.model.Coordinates;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Pictures;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.media.MediaActions;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.Arrays;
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
 * Map (OpenStreetMap) with the birthplaces of all persons; right page of the main window
 * (bookmark "Map"). Each
 * marker consists of the portraits of the persons born there and an arrow pointing at the place;
 * the person selected in the main window is highlighted, clicking a portrait selects the person.
 * Media with a place are there too: a small picture with their number, a click opens them.
 * Another place clicked in the person view (e.g. marriage) is shown in addition.
 * <p>
 * Places without coordinates are looked up via {@link Geocoder} (one request per second); the
 * ones found are stored together in the chronicle at the end via {@code onCoordinates}
 * (one undo step) and never looked up again.
 */
public class MapPane extends BorderPane {

    /** Zoom level for a single place (about city size), also the upper limit when fitting. */
    private static final int PLACE_ZOOM = 11;
    private static final double PORTRAIT_HEIGHT = 46;
    /** Rounded corners of a portrait in a marker. */
    private static final double PORTRAIT_ARC = 8;
    /** Map pin in front of the line below the map, 24 × 24 view box. */
    private static final String PIN = "M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 "
            + "9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z";
    /** At most this many portraits per marker, then "+n". */
    private static final int MAX_PORTRAITS = 3;
    private static final int MAX_TOOLTIP_NAMES = 15;
    /** Width of a medium in a marker. */
    private static final double MAX_PICTURE_WIDTH = 62;

    /** Persons born at the same place, and the media from there. */
    private record Group(String place, Coordinates point, List<Person> persons, List<MediaItem> media) {
    }

    private final MapView map = new MapView();
    /** The map in a frame with a passe-partout, like a picture in the book. */
    private final StackPane frame = new StackPane(map);
    /** Shown instead of the map when the online map is switched off in the settings. */
    private final VBox disabled = new VBox(Styles.hint(Texts.get("map.disabled")));
    private final Label status = new Label();
    private final FamilyTree tree;
    private final MediaActions images;
    private final Consumer<Person> jumpTo;
    private final Consumer<Map<String, Coordinates>> onCoordinates;

    private Person person;
    /** Additionally shown place (not the birthplace), e.g. "Heirat"; otherwise {@code null}. */
    private String focusWhat;
    private Event focusEvent;

    /** Coordinates found in this session (until they are stored in the chronicle). */
    private final Map<String, Coordinates> found = new HashMap<>();
    private final Set<String> notFound = new HashSet<>();
    /** Places of the events in the chronicle whose coordinates are known. */
    private Map<String, Coordinates> known = Map.of();
    private boolean offline;
    /** Places without coordinates that are not looked up, because the place search is switched off. */
    private int withoutCoordinates;
    private int searchTotal;
    private int searchDone;
    /** Fit after opening as soon as there are markers. */
    private boolean fitPending;
    /** Place to centre on after a successful lookup. */
    private String centerWhenFound;

    /**
     * @param jumpTo        selects a person in the main window
     * @param onCoordinates stores the coordinates found (place → coordinates)
     */
    public MapPane(FamilyTree tree, MediaActions images, Consumer<Person> jumpTo,
              Consumer<Map<String, Coordinates>> onCoordinates) {
        this.tree = tree;
        this.images = images;
        this.jumpTo = jumpTo;
        this.onCoordinates = onCoordinates;
        status.setWrapText(true);
        HBox bottom = new HBox(6, Styles.style(BookParts.icon(PIN), "map-pin-icon"), status);
        bottom.setAlignment(Pos.CENTER_LEFT);
        bottom.setPadding(new Insets(12, 0, 0, 0));
        disabled.setAlignment(Pos.CENTER);
        disabled.setPadding(new Insets(24));
        Styles.style(frame, "map-frame");
        Styles.style(this, "map-page");
        Help.on(this, "map-page");
        Help.on(bottom, "map-status");
        Help.on(disabled, "settings-online");
        setCenter(frame);
        setBottom(bottom);
        fitPending = true; // on first showing, fit all birthplaces
    }

    /**
     * The map is shown (bookmark selected): the first time with all birthplaces in view,
     * afterwards with the view shown last and the selected person highlighted.
     */
    public void activate(Person person) {
        if (!Http.Feature.MAP_TILES.allowed()) {
            this.person = person;
            rebuild(); // shows the hint; fitting waits until the map is switched on
            return;
        }
        offline = false; // try again in case the map service could not be reached last time
        if (fitPending) {
            this.person = person;
            focusWhat = null;
            focusEvent = null;
            rebuild();
            fitAll();
        } else {
            update(person);
        }
    }

    /** Centres a particular place of the person, e.g. the place of marriage. */
    public void showPlace(Person person, String what, Event event) {
        this.person = person;
        fitPending = false;
        // the birthplaces are on the map anyway: no extra marker for them
        boolean birth = event.equals(person.getBirth());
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

    /** Follows the person selected in the main window: highlight and pan to their birthplace. */
    public void update(Person person) {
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

    /** After changes: rebuild the markers without moving the map view. */
    public void refresh() {
        if (fitPending && Http.Feature.MAP_TILES.allowed()) {
            activate(person); // just switched on in the settings: show all birthplaces
            return;
        }
        rebuild();
    }

    // --- Markers ----------------------------------------------------------------

    private void rebuild() {
        // switched off in the settings: no map tiles and no place lookups (nothing is sent)
        if (!Http.Feature.MAP_TILES.allowed()) {
            setCenter(disabled);
            status.setText("");
            status.setTooltip(null);
            return;
        }
        if (getCenter() != frame) {
            setCenter(frame);
        }
        known = knownPlaces();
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
            group(groups, place, point).persons().add(p);
        }
        int mediaShown = 0;
        for (MediaItem item : tree.getChronicleData().getMediaItems()) {
            String place = item.details().place();
            Coordinates point = coordinates(item);
            if (point != null) {
                group(groups, place, point).media().add(item);
                mediaShown++;
            } else if (place != null && !notFound.contains(place)) {
                missing.add(place);
            }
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
            selected.persons().add(0, person); // the selected person first
            markers.add(marker(selected, true)); // last = on top
        }
        Coordinates focusPoint = focusEvent == null ? null : coordinates(focusEvent);
        if (focusPoint != null) {
            markers.add(marker(new Group(Texts.get("map.focusPlace", focusPlace, focusWhat), focusPoint, List.of(person),
                    List.of()),
                    true));
        }
        map.setMarkers(markers);
        int shown = groups.values().stream().mapToInt(g -> g.persons().size()).sum();
        boolean searchAllowed = Http.Feature.PLACE_SEARCH.allowed();
        withoutCoordinates = searchAllowed ? 0 : missing.size();
        updateStatus(shown, mediaShown);

        if (searchAllowed && !missing.isEmpty() && searchDone == searchTotal && !offline) {
            search(new ArrayList<>(missing));
        }
    }

    private static Group group(Map<String, Group> groups, String place, Coordinates point) {
        return groups.computeIfAbsent(point.latitude() + "," + point.longitude(),
                k -> new Group(place, point, new ArrayList<>(), new ArrayList<>()));
    }

    /** The first medium as a small picture, with the number if there are more; a click opens them all. */
    private Node mediaCard(Group group) {
        List<MediaItem> media = List.copyOf(group.media());
        MediaItem first = media.stream().filter(MediaItem::isImage).findFirst().orElse(media.get(0));
        StackPane card = new StackPane();
        Node symbol = MediaTiles.tile(first, PORTRAIT_HEIGHT, PORTRAIT_HEIGHT, false);
        if (first.isImage()) {
            Image thumbnail = images.thumbnail(first, 2 * PORTRAIT_HEIGHT);
            ImageView view = new ImageView(thumbnail);
            view.setPreserveRatio(true);
            view.setFitHeight(PORTRAIT_HEIGHT);
            view.setFitWidth(MAX_PICTURE_WIDTH);
            // the marker stands centred above its place, so its size must not change when the picture is there
            StackPane area = new StackPane(view);
            area.setMinSize(MAX_PICTURE_WIDTH, PORTRAIT_HEIGHT);
            area.setMaxSize(MAX_PICTURE_WIDTH, PORTRAIT_HEIGHT);
            card.getChildren().add(area);
            Pictures.onError(thumbnail, () -> area.getChildren().setAll(symbol)); // e.g. the file is missing
        } else {
            card.getChildren().add(symbol);
        }
        Styles.style(card, "map-marker-media");
        HBox box = new HBox(card);
        if (media.size() > 1) {
            Label number = Styles.style(new Label("×\u2009" + media.size()), "map-marker-more");
            number.setMaxHeight(Double.MAX_VALUE);
            box.getChildren().add(number);
        }
        box.setCursor(Cursor.HAND);
        String titles = media.stream().limit(MAX_TOOLTIP_NAMES).map(MediaTiles::title)
                .collect(Collectors.joining("\n"));
        if (media.size() > MAX_TOOLTIP_NAMES) {
            titles += "\n" + Texts.get("map.andMore", media.size() - MAX_TOOLTIP_NAMES);
        }
        Tooltip.install(box, new Tooltip(Texts.get("map.mediaTooltip", media.get(0).details().place(), titles)));
        box.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                images.open(media, media.indexOf(first));
                e.consume();
            }
        });
        return Help.on(box, "map-media");
    }

    /** Portraits of the persons (at most three, then "+n") and the media with a frame, the arrow below. */
    private MapView.Marker marker(Group group, boolean selected) {
        HBox portraits = new HBox(4);
        List<Person> persons = group.persons();
        for (Person p : persons.subList(0, Math.min(MAX_PORTRAITS, persons.size()))) {
            StackPane portrait = new StackPane(images.plainPortrait(p, PORTRAIT_HEIGHT));
            Styles.style(portrait, "map-marker-portrait");
            Rectangle round = new Rectangle();
            round.widthProperty().bind(portrait.widthProperty());
            round.heightProperty().bind(portrait.heightProperty());
            round.setArcWidth(PORTRAIT_ARC);
            round.setArcHeight(PORTRAIT_ARC);
            portrait.setClip(round);
            portrait.setCursor(Cursor.HAND);
            Tooltip.install(portrait, new Tooltip(Texts.get("map.portraitTooltip", PersonFormat.nameWithLifespan(p),
                    group.place())));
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
        if (!group.media().isEmpty()) {
            portraits.getChildren().add(mediaCard(group));
        }
        StackPane frame = new StackPane(portraits);
        Styles.style(frame, "map-marker");
        Polygon arrow = new Polygon(0, 0, 16, 0, 8, 10);
        Styles.style(arrow, "map-marker-arrow");
        if (selected) {
            frame.getStyleClass().add("selected");
            arrow.getStyleClass().add("selected");
        }
        String names = persons.stream().limit(MAX_TOOLTIP_NAMES).map(Person::getFullName)
                .collect(Collectors.joining("\n"));
        if (persons.size() > MAX_TOOLTIP_NAMES) {
            names += "\n" + Texts.get("map.andMore", persons.size() - MAX_TOOLTIP_NAMES);
        }
        Tooltip.install(frame, new Tooltip(names.isEmpty() ? group.place() : group.place() + "\n" + names));
        VBox node = new VBox(frame, arrow);
        Styles.style(node, "map-pin");
        Help.on(node, "map-markers");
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
        for (MediaItem item : tree.getChronicleData().getMediaItems()) {
            Coordinates point = coordinates(item);
            if (point != null) {
                all.add(new MapView.Marker(null, point.latitude(), point.longitude()));
            }
        }
        if (!all.isEmpty()) {
            map.fit(all, PLACE_ZOOM);
            fitPending = false;
        }
    }

    private void updateStatus(int shown, int mediaShown) {
        List<String> parts = new ArrayList<>();
        if (focusEvent != null) {
            parts.add(Texts.get("map.focusStatus", focusWhat, PersonFormat.fullName(person), focusEvent.place()));
        } else if (person != null) {
            String place = place(person.getBirth());
            parts.add(place == null ? Texts.get("map.noBirthplace", PersonFormat.fullName(person))
                    : Texts.get("map.birthplaceOf", PersonFormat.fullName(person), place));
        }
        parts.add(Texts.count("map.personsShown", shown));
        if (mediaShown > 0) {
            parts.add(Texts.count("map.mediaShown", mediaShown));
        }
        if (searchDone < searchTotal) {
            parts.add(Texts.get("map.searching", searchDone, searchTotal));
        }
        if (offline) {
            parts.add(Texts.get("map.offline"));
        }
        if (withoutCoordinates > 0) {
            parts.add(Texts.count("map.placeSearchOff", withoutCoordinates));
        }
        if (!notFound.isEmpty()) {
            parts.add(Texts.count("map.notFoundCount", notFound.size()));
        }
        status.setText(String.join(" · ", parts));
        status.setTooltip(notFound.isEmpty() ? null
                : new Tooltip(Texts.get("map.notFoundTooltip", String.join("\n", notFound))));
    }

    // --- Place lookup -------------------------------------------------------------------

    /** Looks up all places one after another; the ones found are stored together at the end. */
    private void search(List<String> places) {
        Log.info("map", "Place search started for " + places.size() + " places without coordinates");
        searchTotal = places.size();
        searchDone = 0;
        Map<String, Coordinates> results = new HashMap<>();
        for (String place : places) {
            Geocoder.find(place).whenComplete((point, error) -> Platform.runLater(() -> {
                searchDone++;
                if (error != null) {
                    if (!offline) { // only the first error (no place names: they are personal data)
                        Throwable cause = error instanceof java.util.concurrent.CompletionException && error.getCause() != null
                                ? error.getCause() : error;
                        Log.warn("map", "Place search failed: " + cause.getClass().getSimpleName());
                    }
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
        Log.info("map", "Place search finished: " + results.size() + " found, " + notFound.size()
                + " not found" + (offline ? ", service not reachable" : ""));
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
            onCoordinates.accept(results); // one undo step for all places
        }
    }

    // --- Helpers ----------------------------------------------------------------------

    private static String place(Event event) {
        return event == null || event.place() == null || event.place().isBlank() ? null : event.place().trim();
    }

    /** Places of all events whose coordinates are in the chronicle: a medium with the same place needs no search. */
    private Map<String, Coordinates> knownPlaces() {
        Map<String, Coordinates> places = new HashMap<>();
        for (Person p : tree.getPersons()) {
            List<Event> events = new ArrayList<>(Arrays.asList(p.getBirth(), p.getBaptism(), p.getFirstCommunion(),
                    p.getConfirmation(), p.getDeath()));
            p.getSpouseFamilies().forEach(f ->
                    events.addAll(Arrays.asList(f.getEngagement(), f.getMarriage(), f.getDivorce())));
            for (Event event : events) {
                if (place(event) != null && event.hasCoordinates()) {
                    places.putIfAbsent(place(event), new Coordinates(event.latitude(), event.longitude()));
                }
            }
        }
        return places;
    }

    /** Where the medium was taken: as the events at the same place, so they share a marker; {@code null} if not known. */
    private Coordinates coordinates(MediaItem item) {
        String place = item.details().place();
        if (place == null) {
            return null;
        }
        if (known.containsKey(place)) {
            return known.get(place);
        }
        return item.details().point() != null ? item.details().point() : found.get(place);
    }

    /** Coordinates from the chronicle, otherwise those found in this session. */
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
