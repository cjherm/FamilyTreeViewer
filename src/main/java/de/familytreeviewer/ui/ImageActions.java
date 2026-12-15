package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikData;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.ImageTag;
import de.familytreeviewer.model.Person;
import de.familytreeviewer.model.Portrait;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Medien einer geöffneten Datei (Bilder, Audio, Video): hinzufügen, ansehen bzw. abspielen,
 * Personen markieren oder verknüpfen, Übersicht aller Medien, Porträts festlegen (nur aus
 * Bildern). Liefert außerdem Vorschaubilder und Porträt für die Personenansicht.
 */
final class ImageActions implements PersonView.ImageSupport {

    /** Vorgabe-Ausschnitt um eine markierte Stelle (meist ein Gesicht), relativ zur größtmöglichen Höhe. */
    private static final double TAGGED_PORTRAIT_SIZE = 0.35;
    /** Vorgabe-Ausschnitt ohne markierte Stelle: großer Teil der Bildmitte. */
    private static final double UNTAGGED_PORTRAIT_SIZE = 0.8;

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
        jump(openMedia(owner, images, index));
    }

    // --- Porträt -----------------------------------------------------------------------

    @Override
    public Node portrait(Person person, double height) {
        ChronikData data = tree.getChronikData();
        Portrait portrait = data.getPortrait(person.getId());
        ChronikImage image = portrait == null ? null : data.getImage(portrait.file());
        PortraitView view = new PortraitView(image == null ? null : cache.portraitSource(image), portrait, height);
        if (image == null) {
            Tooltip.install(view, new Tooltip("Noch kein Porträt.\nRechtsklick auf ein Bild unten: "
                    + "„Als Porträt verwenden …“"));
            return view;
        }
        view.setCursor(Cursor.HAND);
        Tooltip.install(view, new Tooltip("Klicken, um das Bild zu öffnen\nRechtsklick für weitere Möglichkeiten"));
        view.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                List<ChronikImage> images = imagesOf(person);
                int index = images.indexOf(image);
                open(index >= 0 ? images : List.of(image), Math.max(0, index));
            }
        });
        MenuItem change = new MenuItem("Ausschnitt ändern …");
        change.setOnAction(e -> choosePortrait(owner, person.getId(), image));
        MenuItem remove = new MenuItem("Porträt entfernen");
        remove.setOnAction(e -> removePortrait(person.getId()));
        ContextMenu menu = new ContextMenu(change, remove);
        view.setOnContextMenuRequested(e -> menu.show(view, e.getScreenX(), e.getScreenY()));
        return view;
    }

    /** Porträt nur zum Ansehen (ohne Klick und Kontextmenü), z. B. im Kalender. */
    Node plainPortrait(Person person, double height) {
        ChronikData data = tree.getChronikData();
        Portrait portrait = data.getPortrait(person.getId());
        ChronikImage image = portrait == null ? null : data.getImage(portrait.file());
        return new PortraitView(image == null ? null : cache.portraitSource(image), portrait, height);
    }

    @Override
    public void usePortrait(Person person, ChronikImage image) {
        choosePortrait(owner, person.getId(), image);
    }

    /**
     * Öffnet den Zuschnitt-Dialog und legt das Ergebnis sofort als Porträt fest (eigener
     * Rückgängig-Schritt; die Person wird dabei ggf. mit dem Bild verknüpft).
     */
    private void choosePortrait(Window window, String personId, ChronikImage image) {
        String name = PersonFormat.name(tree, personId);
        cropPortrait(window, personId, image, tree.getChronikData().getPortrait(personId)).ifPresent(portrait -> {
            if (tree.editImages("Porträt von „" + name + "“ festlegen", d -> d.setPortrait(portrait))) {
                onChanged.run();
            }
        });
    }

    /**
     * Zuschnitt-Dialog für ein Bild. Ausgangsausschnitt: {@code existing}, wenn es aus demselben
     * Bild stammt, sonst um die markierte Stelle der Person zentriert, sonst die Bildmitte.
     *
     * @return der gewählte Ausschnitt, oder leer bei Abbruch bzw. wenn das Bild nicht lädt
     */
    private Optional<Portrait> cropPortrait(Window window, String personId, ChronikImage image, Portrait existing) {
        Image full = cache.full(image);
        if (full.isError() || full.getWidth() <= 0) {
            Exception cause = full.getException() != null ? full.getException()
                    : new IOException("Das Bild konnte nicht geladen werden.");
            Dialogs.error(window, "Porträt", "Das Bild konnte nicht geladen werden.", cause);
            return Optional.empty();
        }
        Portrait initial;
        if (existing != null && existing.file().equals(image.file())) {
            initial = existing;
        } else {
            initial = image.tags().stream()
                    .filter(t -> t.personId().equals(personId) && t.isPositioned())
                    .findFirst()
                    .map(t -> new Portrait(personId, image.file(), t.x(), t.y(), TAGGED_PORTRAIT_SIZE))
                    .orElse(new Portrait(personId, image.file(), 0.5, 0.5, UNTAGGED_PORTRAIT_SIZE));
        }
        return new PortraitCropDialog(window, PersonFormat.name(tree, personId), full, initial).showAndWait();
    }

    // --- Porträt im Bearbeiten-Dialog ------------------------------------------------

    /** Porträt-Vorschau und -Auswahl für „Person bearbeiten“; übernommen wird erst mit „OK“. */
    PersonEditDialog.PortraitSupport portraitSupport(Person person) {
        String personId = person.getId();
        return new PersonEditDialog.PortraitSupport() {
            @Override
            public Node preview(PersonEditDialog.PortraitChange change, double height) {
                Portrait portrait = change == null ? tree.getChronikData().getPortrait(personId) : change.portrait();
                ChronikImage source = portrait == null ? null : sourceOf(portrait, change);
                return new PortraitView(source == null ? null : cache.portraitSource(source), portrait, height);
            }

            @Override
            public Optional<PersonEditDialog.PortraitChange> choose(Window window,
                                                                     PersonEditDialog.PortraitChange current) {
                return choosePortraitForEdit(window, person, current);
            }
        };
    }

    /**
     * Änderung an den Bildern, die ein im Bearbeiten-Dialog gewähltes Porträt übernimmt
     * (für {@link FamilyTree#updatePerson}).
     */
    static Consumer<ChronikData> portraitEdit(Person person, PersonEditDialog.PortraitChange change) {
        return d -> {
            if (change.newImage() != null) {
                d.addImage(change.newImage());
            }
            if (change.portrait() == null) {
                d.removePortrait(person.getId());
            } else {
                d.setPortrait(change.portrait());
            }
        };
    }

    private Optional<PersonEditDialog.PortraitChange> choosePortraitForEdit(
            Window window, Person person, PersonEditDialog.PortraitChange current) {
        String personId = person.getId();
        ChronikData data = tree.getChronikData();
        Portrait shown = current == null ? data.getPortrait(personId) : current.portrait();

        List<ChronikImage> own = imagesOf(person).stream().filter(ChronikImage::isImage).toList();
        List<ChronikImage> others = data.getImages().stream()
                .filter(i -> i.isImage() && !i.shows(personId)).toList();
        PortraitSourceDialog.Choice choice = new PortraitSourceDialog(window, person.getFullName(), own, others,
                shown == null ? null : shown.file(), i -> cache.thumbnail(i, 90)).showAndWait().orElse(null);

        if (choice instanceof PortraitSourceDialog.Remove) {
            return Optional.of(new PersonEditDialog.PortraitChange(null, null));
        }
        if (choice instanceof PortraitSourceDialog.Existing existing) {
            return cropPortrait(window, personId, existing.image(), shown)
                    .map(p -> new PersonEditDialog.PortraitChange(p, null));
        }
        if (choice instanceof PortraitSourceDialog.FromDisk) {
            File source = ChronikFileChooser.showImageDialog(window, "Foto für das Porträt wählen");
            List<ChronikImage> imported = source == null ? null : importFiles(List.of(source), true);
            if (imported == null) {
                return Optional.empty();
            }
            ChronikImage image = imported.get(0);
            return cropPortrait(window, personId, image, null)
                    .map(p -> new PersonEditDialog.PortraitChange(p, image));
        }
        return Optional.empty();
    }

    /** Bild, aus dem das Porträt stammt: ein gerade gewähltes neues Foto oder ein Bild der Chronik. */
    private ChronikImage sourceOf(Portrait portrait, PersonEditDialog.PortraitChange change) {
        if (change != null && change.newImage() != null && change.newImage().file().equals(portrait.file())) {
            return change.newImage();
        }
        return tree.getChronikData().getImage(portrait.file());
    }

    private void removePortrait(String personId) {
        String name = PersonFormat.name(tree, personId);
        if (tree.editImages("Porträt von „" + name + "“ entfernen", d -> d.removePortrait(personId))) {
            onChanged.run();
        }
    }

    // --- Menü ------------------------------------------------------------------------

    /** „Medien hinzufügen“: Medien ohne Personenbezug hinzufügen und zum Markieren öffnen. */
    void addImages() {
        jump(addImages(owner));
    }

    /** „Alle Medien“: Übersicht über alle Medien der Chronik (für die rechte Seite des Hauptfensters). */
    GalleryView galleryView(Consumer<Person> jumpTo) {
        return new GalleryView(tree, cache, this::openMedia, this::addImages, jumpTo);
    }

    // --- Personen bearbeiten -----------------------------------------------------

    /**
     * Kopiert die Dateien in die Chronik und verknüpft sie (noch ohne Stelle) mit der Person.
     * Die Medien werden dadurch noch nicht hinzugefügt (das geschieht zusammen mit der
     * Bearbeitung der Person, siehe {@link FamilyTree#updatePerson}).
     *
     * @return die neuen Medien, oder {@code null} bei einem Fehler
     */
    List<ChronikImage> importFor(Person person, List<File> files) {
        List<ChronikImage> imported = importFiles(files, false);
        return imported == null ? null : imported.stream()
                .map(i -> i.withTag(ImageTag.withoutPosition(person.getId())))
                .toList();
    }

    // --- Intern ------------------------------------------------------------------------

    /** @return Person, zu der gesprungen werden soll, oder {@code null} */
    private Person addImages(Window window) {
        List<ChronikImage> imported = importFiles(ChronikFileChooser.showMediaDialog(window), false);
        if (imported == null || imported.isEmpty()) {
            return null;
        }
        String description = imported.size() == 1 ? "Mediendatei hinzufügen"
                : imported.size() + " Mediendateien hinzufügen";
        tree.editImages(description, d -> imported.forEach(d::addImage));
        onChanged.run();
        return openMedia(window, imported, 0);
    }

    /**
     * Öffnet ein Medium und wartet, bis das Fenster geschlossen ist: Bilder im Bildfenster
     * (Ansehen und Markieren), Audio und Video im Abspielfenster. Geblättert wird jeweils durch die
     * Medien derselben Gruppe (Bilder bzw. Audio/Video) aus der Liste.
     *
     * @return Person, zu der gesprungen werden soll, oder {@code null}
     */
    private Person openMedia(Window window, List<ChronikImage> media, int index) {
        ChronikImage chosen = media.get(index);
        List<ChronikImage> group = media.stream().filter(m -> m.isImage() == chosen.isImage()).toList();
        int start = group.indexOf(chosen);
        if (chosen.isImage()) {
            return new ImageTagWindow(window, tree, cache, group, start, persons, onChanged, this::choosePortrait)
                    .showAndWait();
        }
        return new MediaPlayerWindow(window, tree, file, group, start, persons, onChanged).showAndWait();
    }

    /**
     * @param imagesOnly nur Bilder zulassen (z. B. für Porträts)
     * @return die neuen Medien (ohne Markierungen), oder {@code null} bei einem Fehler
     */
    private List<ChronikImage> importFiles(List<File> files, boolean imagesOnly) {
        List<ChronikImage> imported = new ArrayList<>();
        for (File f : files) {
            try {
                imported.add(imagesOnly ? file.importImage(f.toPath()) : file.importMedia(f.toPath()));
            } catch (IOException e) {
                Dialogs.error(owner, "Datei konnte nicht hinzugefügt werden", f.getAbsolutePath(), e);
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
