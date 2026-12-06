package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.ImageTag;
import de.familytreeviewer.model.Person;
import javafx.scene.image.Image;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Bilder einer geöffneten Datei: hinzufügen, ansehen und markieren, Übersicht aller Bilder.
 * Liefert außerdem die Vorschaubilder für die Personenansicht.
 */
final class ImageActions implements PersonView.ImageSupport {

    private final Window owner;
    private final ChronikDocument file;
    private final FamilyTree tree;
    private final ImageCache cache;
    private final Supplier<List<Person>> persons;
    private final Runnable onChanged;
    private final Consumer<Person> jumpTo;

    /**
     * @param persons   Personen für die Auswahlliste beim Markieren (sortiert)
     * @param onChanged wird nach jeder Änderung an Bildern aufgerufen
     * @param jumpTo    springt zu einer Person (z. B. „Zu … springen“ im Bildfenster)
     */
    ImageActions(Window owner, ChronikDocument file, Supplier<List<Person>> persons,
                 Runnable onChanged, Consumer<Person> jumpTo) {
        this.owner = owner;
        this.file = file;
        this.tree = file.getTree();
        this.cache = new ImageCache(file);
        this.persons = persons;
        this.onChanged = onChanged;
        this.jumpTo = jumpTo;
    }

    // --- Vorschauleiste der Personenansicht --------------------------------------

    @Override
    public List<ChronikImage> imagesOf(Person person) {
        return tree.getChronikData().getImagesOf(person.getId());
    }

    @Override
    public Image thumbnail(ChronikImage image, double height) {
        return cache.thumbnail(image, height);
    }

    @Override
    public void open(List<ChronikImage> images, int index) {
        jump(openImages(owner, images, index));
    }

    // --- Menü ------------------------------------------------------------------------

    /** „Bild/er hinzufügen“: Bilder ohne Personenbezug hinzufügen und zum Markieren öffnen. */
    void addImages() {
        jump(addImages(owner));
    }

    /** „Alle Bilder“: Übersicht über alle Bilder der Chronik. */
    void showGallery() {
        jump(new ImageGalleryWindow(owner, tree, cache, this::openImages, this::addImages).showAndWait());
    }

    // --- Personen bearbeiten -----------------------------------------------------

    /**
     * Kopiert die Dateien in die Chronik und verknüpft sie (noch ohne Stelle) mit der Person.
     * Die Bilder werden dadurch noch nicht hinzugefügt (das geschieht zusammen mit der
     * Bearbeitung der Person, siehe {@link FamilyTree#updatePerson}).
     *
     * @return die neuen Bilder, oder {@code null} bei einem Fehler
     */
    List<ChronikImage> importFor(Person person, List<File> files) {
        List<ChronikImage> imported = importImages(files);
        return imported == null ? null : imported.stream()
                .map(i -> i.withTag(ImageTag.withoutPosition(person.getId())))
                .toList();
    }

    // --- Intern ------------------------------------------------------------------------

    /** @return Person, zu der gesprungen werden soll, oder {@code null} */
    private Person addImages(Window window) {
        List<ChronikImage> imported = importImages(ChronikFileChooser.showImagesDialog(window));
        if (imported == null || imported.isEmpty()) {
            return null;
        }
        String description = imported.size() == 1 ? "Bild hinzufügen" : imported.size() + " Bilder hinzufügen";
        tree.editImages(description, d -> imported.forEach(d::addImage));
        onChanged.run();
        return openImages(window, imported, 0);
    }

    /**
     * Öffnet Bilder zum Ansehen und Markieren und wartet, bis das Fenster geschlossen ist.
     *
     * @return Person, zu der gesprungen werden soll, oder {@code null}
     */
    private Person openImages(Window window, List<ChronikImage> images, int index) {
        return new ImageTagWindow(window, tree, cache, images, index, persons, onChanged).showAndWait();
    }

    /** @return die neuen Bilder (ohne Markierungen), oder {@code null} bei einem Fehler */
    private List<ChronikImage> importImages(List<File> files) {
        List<ChronikImage> imported = new ArrayList<>();
        for (File f : files) {
            try {
                imported.add(file.importImage(f.toPath()));
            } catch (IOException e) {
                Dialogs.error(owner, "Bild konnte nicht hinzugefügt werden", f.getAbsolutePath(), e);
                return null;
            }
        }
        return imported;
    }

    private void jump(Person person) {
        if (person != null) {
            jumpTo.accept(person);
        }
    }
}
