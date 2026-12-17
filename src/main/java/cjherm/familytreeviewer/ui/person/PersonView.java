package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Age;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.media.MediaSection;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.shape.SVGPath;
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
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static cjherm.familytreeviewer.ui.person.PersonViewParts.section;

/**
 * Shows the data of a person and their immediate family.
 * <p>
 * The buttons on the left and right jump to the next older or next younger sibling
 * (parents and children are reached via the family tree or the links in the text).
 * The pencil button at the top right opens the edit dialog.
 * Relatives in the text are also shown as links.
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
    }

    private static final double NAV_BUTTON_WIDTH = 110;
    /** Width of the side bars; kept even when the button is hidden. */
    private static final double SIDE_BAR_WIDTH = 40;

    private final Consumer<Person> navigator;
    private final VBox content = new VBox(16);

    private final Button editButton = editButton();
    private final Button olderSiblingButton = navButton(Texts.get("personView.siblings"));
    private final Button youngerSiblingButton = navButton(Texts.get("personView.siblings"));

    /** Height of the portrait; width in passport format. */
    private static final double PORTRAIT_HEIGHT = 140;

    private final MediaSupport images;
    private final MediaSection media;
    private final PersonViewParts parts;
    private final LifeSections life;
    private final FamilySections family;
    private final BooleanSupplier nameDays;
    private Person person;

    /**
     * @param navigator called when jumping to a relative
     * @param onEdit    called with the shown person when "Edit" is clicked
     * @param images    portrait on top and images for the media section
     * @param nameDays  whether name days are switched on in the settings (asked on every display)
     */
    public PersonView(Consumer<Person> navigator, Consumer<Person> onEdit, MediaSupport images,
                      BooleanSupplier nameDays) {
        this.navigator = navigator;
        this.nameDays = nameDays;
        this.images = images;
        this.media = new MediaSection(images);
        this.parts = new PersonViewParts(navigator);
        this.life = new LifeSections(parts);
        this.family = new FamilySections(parts);

        content.setPadding(new Insets(24));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        Styles.style(scroll, "person-view-scroll"); // without a border, separator lines are enough
        setCenter(scroll);

        editButton.setOnAction(e -> onEdit.accept(person));
        olderSiblingButton.setOnAction(e -> navigateTo(person.getOlderSibling()));
        youngerSiblingButton.setOnAction(e -> navigateTo(person.getYoungerSibling()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        setTop(navBar(spacer, editButton));
        setLeft(sideBar(olderSiblingButton, -90));
        setRight(sideBar(youngerSiblingButton, 90));

        showEmpty();
    }

    /** Shows the current person again (e.g. after changes to images). */
    public void refresh() {
        show(person);
    }

    public void showEmpty() {
        person = null;
        updateNavButtons();
        content.getChildren().setAll(new Label(Texts.get("personView.noPerson")));
    }

    public void show(Person person) {
        if (person == null) {
            showEmpty();
            return;
        }
        this.person = person;
        updateNavButtons();
        List<Node> items = new ArrayList<>();

        Label name = new Label(PersonFormat.fullName(person));
        name.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        LocalDate today = LocalDate.now();
        Optional<Age> age = Age.of(person, today);
        // one line, e.g. "née Müller, 1923–2008, died at the age of 84" or "* 1976, 50 years old"
        List<String> parts = new ArrayList<>();
        if (person.getBirthSurname() != null) {
            parts.add(Texts.get("person.bornAs", person.getBirthSurname()));
        }
        String span = PersonFormat.lifespan(person);
        if (!span.isEmpty()) {
            parts.add(span);
        }
        if (age.isPresent()) {
            String ageText = PersonFormat.age(age.get(), parts.isEmpty());
            parts.add(age.get().deceased() ? ageText : Texts.get("age.living", ageText));
        }
        VBox title = new VBox(2, name);
        if (!parts.isEmpty()) {
            title.getChildren().add(Styles.label(String.join(", ", parts), Styles.SECONDARY));
        }
        Age.daysUntilBirthday(person, today).ifPresent(days ->
                title.getChildren().add(Styles.label(PersonFormat.birthday(days, person.isDeceased()), Styles.BIRTHDAY)));
        HBox header = new HBox(16, images.portrait(person, PORTRAIT_HEIGHT), title);
        header.setAlignment(Pos.CENTER_LEFT);
        items.add(header);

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
            items.add(section(Texts.get("page.media"), mediaContent));
        }

        content.getChildren().setAll(items);
    }

    // --- Navigation --------------------------------------------------------

    private void updateNavButtons() {
        editButton.setDisable(person == null);
        showIfPresent(olderSiblingButton, person == null ? null : person.getOlderSibling(), null);
        showIfPresent(youngerSiblingButton, person == null ? null : person.getYoungerSibling(), null);
    }

    /**
     * Hides the button if there is no target; its space stays free.
     *
     * @param text label, or {@code null} for "Brother"/"Sister" depending on the target
     */
    private static void showIfPresent(Button button, Person target, String text) {
        button.setVisible(target != null);
        button.setTooltip(tooltip(target));
        if (target != null) {
            button.setText(text != null ? text : siblingLabel(target));
        }
    }

    private static String siblingLabel(Person sibling) {
        return switch (sibling.getSex()) {
            case MALE -> Texts.get("personView.brother");
            case FEMALE -> Texts.get("personView.sister");
            case UNKNOWN -> Texts.get("personView.siblings");
        };
    }

    private static Tooltip tooltip(Person target) {
        return target == null ? null : new Tooltip(PersonFormat.nameWithLifespan(target));
    }

    private void navigateTo(Person target) {
        if (target != null) {
            navigator.accept(target);
        }
    }

    /** Pencil symbol (Material Icons "edit", Apache License 2.0), 24 × 24. */
    private static final String PENCIL = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25z"
            + "M20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";

    /** "Edit" button as a pencil symbol; the text is in the tooltip. */
    private static Button editButton() {
        SVGPath pencil = Styles.style(new SVGPath(), "edit-icon");
        pencil.setContent(PENCIL);
        pencil.setScaleX(0.75);
        pencil.setScaleY(0.75);
        Button button = new Button();
        button.setGraphic(new Group(pencil));
        button.setTooltip(new Tooltip(Texts.get("personView.edit")));
        button.setAccessibleText(Texts.get("personView.edit"));
        return button;
    }

    private static Button navButton(String text) {
        Button button = new Button(text);
        button.setMinWidth(NAV_BUTTON_WIDTH);
        return button;
    }

    /** Side bar with a button rotated by {@code angle} degrees, vertically centred. */
    private static StackPane sideBar(Button button, double angle) {
        button.setRotate(angle);
        StackPane bar = new StackPane(new Group(button));
        bar.setMinWidth(SIDE_BAR_WIDTH);
        bar.setPrefWidth(SIDE_BAR_WIDTH);
        bar.setStyle("-fx-background-color: -fx-background;");
        return bar;
    }

    private static HBox navBar(Node... nodes) {
        HBox bar = new HBox(8, nodes);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));
        bar.setStyle("-fx-background-color: -fx-background;");
        return bar;
    }
    /** Click on a place: shows it on the in-app map (instead of the browser). */
    public void setOnShowPlace(BiConsumer<String, Event> handler) {
        parts.setOnShowPlace(handler);
    }
}
