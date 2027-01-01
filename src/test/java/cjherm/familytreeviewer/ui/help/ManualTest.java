package cjherm.familytreeviewer.ui.help;

import cjherm.familytreeviewer.texts.Texts;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManualTest {

    private static final Path SOURCES = Path.of("src/main/java/cjherm/familytreeviewer/ui");
    private static final Path TEXTS = Path.of("src/main/resources/cjherm/familytreeviewer/manual");
    /** A statement that names entries: Help.on, button, onRows, addKey, the rows of a settings form, a media window. */
    private static final Pattern STATEMENT = Pattern.compile("(?:Help\\.\\w+|\\.help|topBar)\\([^;]*;", Pattern.DOTALL);
    private static final Pattern ENTRY = Pattern.compile("\"([a-z]+(?:-[a-z]+)*)\"");
    /** Style classes that stand in the same statements. */
    private static final Set<String> NO_ENTRIES = Set.of("toolbar", "gallery", "conflict");

    private final Manual manual = Manual.load();

    @Test
    void everyEntryIdIsUnique() {
        Set<String> seen = new HashSet<>();
        manual.places().forEach(place -> assertTrue(seen.add(place.section().id()), place.section().id()));
        assertTrue(seen.size() > 50);
    }

    @Test
    void everyEntryHasText() {
        manual.places().forEach(place -> assertFalse(place.section().blocks().isEmpty(), place.section().id()));
    }

    @Test
    void everyEntryNamedInTheCodeExists() throws IOException {
        Set<String> missing = new TreeSet<>();
        int found = 0;
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher statement = STATEMENT.matcher(Files.readString(file));
                while (statement.find()) {
                    Matcher entry = ENTRY.matcher(statement.group());
                    while (entry.find()) {
                        found++;
                        if (manual.find(entry.group(1)).isEmpty() && !NO_ENTRIES.contains(entry.group(1))) {
                            missing.add(file.getFileName() + ": " + entry.group(1));
                        }
                    }
                }
            }
        }
        assertTrue(found > 60, "only " + found + " found");
        assertEquals(Set.of(), missing);
    }

    @Test
    void everyLinkLeadsToAnEntry() {
        for (Manual.Place place : manual.places()) {
            for (Manual.Block block : place.section().blocks()) {
                for (Manual.Span span : block.spans()) {
                    if (span.target() != null) {
                        assertTrue(manual.find(span.target()).isPresent(),
                                place.section().id() + " → " + span.target());
                    }
                }
            }
        }
    }

    @Test
    void everyNameOfAButtonIsAKnownText() throws IOException {
        try (Stream<Path> files = Files.walk(TEXTS)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".md")).toList()) {
                Matcher label = Manual.LABEL.matcher(Files.readString(file));
                while (label.find()) {
                    String text = Texts.get(label.group(1));
                    assertFalse(text.equals(label.group(1)) || text.contains("{0}"), file + ": " + label.group(1));
                }
            }
        }
        // nothing was left unread, e.g. a heading with a wrong ID or a mistyped label
        for (Manual.Place place : manual.places()) {
            place.section().blocks().forEach(block -> assertFalse(block.text().matches("(?s).*([{}]|\\*\\*|]\\(|^#).*"),
                    place.section().id() + ": " + block.text()));
        }
    }

    @Test
    void readsAllKindsOfBlocks() {
        List<Manual.Chapter> chapters = Manual.parse("""
                # One {#one}
                Two lines
                of a **bold** paragraph.
                1. First
                2. See [there](#two-a)
                - {common.cancel}
                > Tip

                # Two {#two}
                ## Part {#two-a}
                Text
                """);
        assertEquals(2, chapters.size());
        List<Manual.Block> blocks = chapters.get(0).sections().get(0).blocks();
        assertEquals(List.of(Manual.BlockType.TEXT, Manual.BlockType.STEP, Manual.BlockType.STEP,
                Manual.BlockType.BULLET, Manual.BlockType.TIP), blocks.stream().map(Manual.Block::type).toList());
        assertEquals("Two lines of a bold paragraph.", blocks.get(0).text());
        assertEquals("two-a", blocks.get(2).spans().get(1).target());
        assertEquals(Texts.get("common.cancel"), blocks.get(3).text());
        assertEquals("two-a", chapters.get(1).sections().get(1).id());
    }

    @Test
    void searchNeedsAllWordsAndPutsTitlesFirst() {
        assertTrue(manual.search(" ").isEmpty());
        assertTrue(manual.search("zzzz").isEmpty());
        assertEquals("edit-name-day", manual.search("name day").get(0).section().id());
        assertEquals(List.of("formats"), manual.search("heic").stream().map(p -> p.section().id()).toList());
    }

    @Test
    void pointerFindsTheInnermostEntryAlsoOfDisabledNodes() {
        Pane inner = pane(10, 10, 50, 50);
        Pane plain = pane(0, 0, 20, 20);
        inner.getChildren().add(plain);
        inner.setDisable(true);
        Pane hidden = pane(0, 0, 200, 200);
        hidden.setVisible(false);
        Pane outer = pane(0, 0, 200, 200);
        outer.getChildren().addAll(Help.on(inner, "inner"), Help.on(hidden, "hidden"));
        Group root = new Group(Help.on(outer, "outer"));

        assertSame(inner, HelpPointer.entryAt(root, 15, 15));
        assertSame(outer, HelpPointer.entryAt(root, 100, 100));
        assertNull(HelpPointer.entryAt(root, 300, 300));
    }

    private static Pane pane(double x, double y, double width, double height) {
        Pane pane = new Pane();
        pane.resizeRelocate(x, y, width, height);
        pane.setManaged(false);
        return pane;
    }
}
