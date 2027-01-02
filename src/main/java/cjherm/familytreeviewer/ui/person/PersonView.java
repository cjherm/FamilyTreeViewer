package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Age;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.RelativeActions;
import cjherm.familytreeviewer.ui.common.SelectableText;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.LifeText;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.person.MediaSection;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static cjherm.familytreeviewer.ui.person.PersonViewParts.section;

/**
 * Shows the data of a person and their immediate family.
 * <p>
 * The pencil button at the top right opens the edit dialog.
 * Relatives in the text are shown as links.
 */
public class PersonView extends BorderPane {

    /** Access to the images of the chronicle for the media section. */
    public interface MediaSupport {
        /** All images on which the person is tagged or with which they are linked. */
        List<MediaItem> mediaOf(Person person);

        /** Thumbnail at the given height. */
        Image thumbnail(MediaItem image, double height);

        /** Opens the images for viewing and tagging, starting at {@code index}. */
        void open(List<MediaItem> images, int index);

        /** Portrait of the person (or a placeholder) at the given height, with click and context menu actions. */
        Node portrait(Person person, double height);

        /** Sets a crop of the image as the person's portrait (with the crop dialog). */
        void usePortrait(Person person, MediaItem image);

        /** Lets the user choose media files, adds them linked with the person and opens them for tagging. */
        void addMedia(Person person);
    }

    private final VBox content = new VBox(18);
    /** "No persons yet", centred over the page while the chronicle is empty. */
    private final Label emptyNotice = Styles.emptyChronicle(Texts.get("emptyChronicle.text"));

    private final Button editButton = iconButton(PENCIL, "personView.edit");
    private final MenuButton addButton = new MenuButton();
    private final Button deleteButton = iconButton(BookParts.TRASH, "personView.delete");

    /** Height of the oval portrait; width in passport format. */
    private static final double PORTRAIT_HEIGHT = 150;

    private final MediaSupport images;
    private final MediaSection media;
    private final PersonViewParts parts;
    private final LifeSections life;
    private final FamilySections family;
    private final BooleanSupplier nameDays;
    private final BooleanSupplier lifeText;
    private Person person;

    /**
     * @param navigator called when jumping to a relative
     * @param onEdit    called with the shown person when "Edit" is clicked
     * @param relatives adding relatives ("+") and deleting the person
     * @param images    portrait on top and images for the media section
     * @param nameDays  whether name days are switched on in the settings (asked on every display)
     * @param lifeText  whether the text about the life is shown (asked on every display)
     */
    private final RelativeActions relatives;
    private BooleanSupplier hasPersons = () -> true;

    public PersonView(Consumer<Person> navigator, Consumer<Person> onEdit, RelativeActions relatives,
                      MediaSupport images, BooleanSupplier nameDays, BooleanSupplier lifeText) {
        this.nameDays = nameDays;
        this.lifeText = lifeText;
        this.relatives = relatives;
        this.images = images;
        this.media = new MediaSection(images);
        this.parts = new PersonViewParts(navigator);
        this.life = new LifeSections(parts);
        this.family = new FamilySections(parts);

        Styles.style(this, "person-view");
        Help.on(this, "person-page");
        Styles.style(content, "person-view-content");
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        Styles.style(scroll, "person-view-scroll"); // without a border, separator lines are enough
        emptyNotice.setVisible(false);
        setCenter(new StackPane(scroll, emptyNotice));

        editButton.setOnAction(e -> onEdit.accept(person));
        deleteButton.setOnAction(e -> relatives.delete(person));
        addButton.setGraphic(icon(BookParts.PLUS));
        Styles.style(addButton, "primary-button");
        addButton.setTooltip(new Tooltip(Texts.get("personView.add")));
        addButton.setAccessibleText(Texts.get("personView.add"));
        addButton.setOnShowing(e -> addButton.getItems().setAll(addItems()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        setTop(navBar(spacer, Help.on(addButton, "person-add"), Help.on(editButton, "person-edit"),
                Help.on(deleteButton, "person-delete")));

        showEmpty();
    }

    /**
     * Built when the menu opens: father and mother only while missing, "Add other person" below a separator, then
     * "Add media" (not without a person).
     */
    private List<MenuItem> addItems() {
        List<MenuItem> items = RelativeActions.addItemsWithOther(person, relatives);
        if (person != null) {
            Person shown = person;
            MenuItem addMedia = new MenuItem(Texts.get("media.add"));
            addMedia.setOnAction(e -> images.addMedia(shown));
            items.add(new SeparatorMenuItem());
            items.add(addMedia);
        }
        return items;
    }

    /** Shows the current person again (e.g. after changes to images). */
    public void refresh() {
        show(person);
    }

    void showEmpty() {
        person = null;
        setButtonsDisabled(true);
        boolean empty = !hasPersons.getAsBoolean();
        emptyNotice.setVisible(empty);
        addButton.setDisable(false); // without a person it offers only "Add other person"
        if (empty) {
            content.getChildren().clear();
        } else {
            content.getChildren().setAll(new Label(Texts.get("personView.noPerson")));
        }
    }

    /** Whether the chronicle has persons; without, the page says so in the middle. */
    public void setHasPersons(BooleanSupplier hasPersons) {
        this.hasPersons = hasPersons;
    }

    public void show(Person person) {
        if (person == null) {
            showEmpty();
            return;
        }
        this.person = person;
        emptyNotice.setVisible(false);
        setButtonsDisabled(false);
        List<Node> items = new ArrayList<>();

        Label name = Styles.label(PersonFormat.fullName(person), "person-name");
        name.setWrapText(true);
        LocalDate today = LocalDate.now();
        String details = PersonFormat.subtitle(person, today);
        VBox title = new VBox(6, name);
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);
        if (!details.isEmpty()) {
            Label subtitle = Styles.label(details, "person-subtitle");
            subtitle.setWrapText(true);
            title.getChildren().add(subtitle);
        }
        Age.daysUntilBirthday(person, today).ifPresent(days ->
                title.getChildren().add(Styles.label(PersonFormat.birthday(days, person.isDeceased()), Styles.BIRTHDAY)));
        Node portrait = BookParts.medallion(images.portrait(person, PORTRAIT_HEIGHT), PortraitView.width(PORTRAIT_HEIGHT),
                PORTRAIT_HEIGHT, true);
        HBox header = new HBox(26, Help.on(portrait, "person-portrait"), title);
        header.setAlignment(Pos.CENTER_LEFT);
        items.add(header);
        String story = lifeText.getAsBoolean() ? LifeText.shown(person) : "";
        if (!story.isEmpty()) {
            SelectableText text = new SelectableText(story, "life-text");
            text.setMinHeight(Region.USE_PREF_SIZE);
            items.add(Help.on(text, "life-text"));
        }

        // which sections and rows are shown: see PersonRows
        boolean nameDays = this.nameDays.getAsBoolean();
        for (PersonRows.Section section : PersonRows.sections(person, nameDays)) {
            items.add(switch (section) {
                case PERSONAL_DATA -> section(Texts.get("personView.personalData"), life.personalData(person, nameDays));
                case EDUCATION -> section(Texts.get("personView.education"),
                        life.activities(person.getEducation(), Texts.get("personView.education")));
                case OCCUPATION -> section(Texts.get("personView.occupation"),
                        life.activities(person.getOccupations(), Texts.get("personView.occupation")));
                case PARENTS -> section(Texts.get("personView.parents"), family.parents(person));
                case SIBLINGS -> section(Texts.get("personView.siblings"), family.siblings(person));
                case PARTNERS_AND_CHILDREN ->
                        section(Texts.get("personView.partnersAndChildren"), family.partnersAndChildren(person));
                case NOTES -> section(Texts.get("personView.notes"), life.notes(person));
            });
        }
        Node mediaContent = media.content(person); // always the last section, if there are media
        if (mediaContent != null) {
            items.add(Help.on(section(Texts.get("page.media"), mediaContent), "person-media"));
        }

        content.getChildren().setAll(items);
    }

    /** Pencil symbol (Material Icons "edit", Apache License 2.0), 24 × 24. */
    private static final String PENCIL = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25z"
            + "M20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";

    private void setButtonsDisabled(boolean disabled) {
        editButton.setDisable(disabled);
        addButton.setDisable(disabled);
        deleteButton.setDisable(disabled);
    }

    /** Button showing a symbol; the text ({@code key}) is in the tooltip. */
    private static Button iconButton(String path, String key) {
        Button button = new Button();
        button.setGraphic(icon(path));
        Styles.style(button, "icon-button");
        button.setTooltip(new Tooltip(Texts.get(key)));
        button.setAccessibleText(Texts.get(key));
        return button;
    }

    private static Node icon(String path) {
        return BookParts.icon(path);
    }

    private static HBox navBar(Node... nodes) {
        HBox bar = new HBox(8, nodes);
        bar.setAlignment(Pos.CENTER_LEFT);
        return Styles.style(bar, "page-header");
    }
    /** Click on a place: shows it on the in-app map (instead of the browser). */
    public void setOnShowPlace(BiConsumer<String, Event> handler) {
        parts.setOnShowPlace(handler);
    }
}
