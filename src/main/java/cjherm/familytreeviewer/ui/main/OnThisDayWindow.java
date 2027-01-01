package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.OnThisDay;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.OnThisDayText;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.NameDayField;
import cjherm.familytreeviewer.ui.person.PortraitView;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import java.util.function.Consumer;

/**
 * "On this day": what happened in the chronicle on today's day (user's wish 2026-12-22). Shown after opening, at most
 * once a day per chronicle and only if there is something, and any time from the menu. The book stays usable meanwhile;
 * a click on an entry shows the person there.
 */
final class OnThisDayWindow {

    private static final double PORTRAIT_HEIGHT = 56;
    private static final double WIDTH = 480;
    private static final double MAX_LIST_HEIGHT = 440;

    private final Window owner;
    private final FamilyTree tree;
    private final String chronicleId;
    private final MediaActions images;
    private final Consumer<Person> jumpTo;
    private Dialog<Void> open;

    OnThisDayWindow(Window owner, FamilyTree tree, String chronicleId, MediaActions images, Consumer<Person> jumpTo) {
        this.owner = owner;
        this.tree = tree;
        this.chronicleId = chronicleId;
        this.images = images;
        this.jumpTo = jumpTo;
    }

    /** After opening the chronicle: only if switched on, not yet shown today, and there is something. */
    void showOnOpening() {
        LocalDate today = LocalDate.now();
        if (!AppSettings.isOnThisDay() || today.toString().equals(AppSettings.getOnThisDayShown(chronicleId))) {
            return;
        }
        List<OnThisDay> entries = entries(today);
        if (!entries.isEmpty()) {
            AppSettings.setOnThisDayShown(chronicleId, today.toString());
            show(entries, today);
        }
    }

    /** From the menu: always, also if there is nothing today. */
    void show() {
        LocalDate today = LocalDate.now();
        show(entries(today), today);
    }

    private List<OnThisDay> entries(LocalDate today) {
        return OnThisDay.on(tree, today, ChroniclePreferencesFlow.of(tree).nameDays());
    }

    private void show(List<OnThisDay> entries, LocalDate today) {
        if (open != null) {
            open.close();
        }
        Log.info("ui", "On this day: " + entries.size() + " entries");
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.initModality(Modality.NONE); // the book stays usable
        dialog.setTitle(Texts.get("onThisDay.title"));
        dialog.setHeaderText(Texts.get("onThisDay.header", NameDayField.longText(MonthDay.from(today))));
        Dialogs.bookHeader(dialog, Help.button("on-this-day"));

        VBox list = new VBox(8);
        list.setPadding(new Insets(2, 12, 2, 2));
        entries.forEach(entry -> list.getChildren().add(row(entry)));
        CheckBox onOpening = new CheckBox(Texts.get("onThisDay.onOpening"));
        onOpening.setSelected(AppSettings.isOnThisDay());
        onOpening.setOnAction(e -> AppSettings.setOnThisDay(onOpening.isSelected()));

        VBox content = new VBox(12, entries.isEmpty() ? new Label(Texts.get("onThisDay.nothing")) : scroll(list),
                onOpening);
        content.setPadding(new Insets(10));
        content.setPrefWidth(WIDTH);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(Dialogs.closeButton());
        dialog.setOnHidden(e -> {
            if (open == dialog) {
                open = null;
            }
        });
        open = dialog;
        dialog.show();
    }

    /** As high as the entries need, with a scroll bar if they are too many. */
    private static Node scroll(VBox list) {
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMaxHeight(MAX_LIST_HEIGHT);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private Node row(OnThisDay entry) {
        HBox portraits = new HBox(4);
        for (Person person : entry.persons()) {
            Node portrait = BookParts.medallion(images.plainPortrait(person, PORTRAIT_HEIGHT),
                    PortraitView.width(PORTRAIT_HEIGHT), PORTRAIT_HEIGHT, false);
            Tooltip.install(portrait, new Tooltip(Texts.get("onThisDay.showPerson", PersonFormat.fullName(person))));
            onClick(portrait, person);
            portraits.getChildren().add(portrait);
        }
        portraits.setMinWidth(HBox.USE_PREF_SIZE);
        Label sentence = new Label(OnThisDayText.of(entry));
        sentence.setWrapText(true);
        sentence.setMinHeight(Label.USE_PREF_SIZE);
        Styles.style(sentence, "on-this-day-text");
        VBox text = new VBox(2, sentence);
        text.setAlignment(Pos.CENTER_LEFT);
        String detail = PersonFormat.event(entry.event());
        if (!detail.isEmpty()) {
            Label when = Styles.label(detail, Styles.SECONDARY);
            when.setWrapText(true);
            when.setMinHeight(Label.USE_PREF_SIZE);
            text.getChildren().add(when);
        }
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(12, portraits, text);
        row.setAlignment(Pos.CENTER_LEFT);
        Styles.style(row, "on-this-day");
        if (entry.isRound()) {
            Styles.style(row, "round");
        }
        onClick(row, entry.persons().get(0));
        return row;
    }

    private void onClick(Node node, Person person) {
        node.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                e.consume(); // a portrait of a couple shows that person, not the first one
                if (tree.getPerson(person.getId()) == person) { // may have been deleted meanwhile
                    jumpTo.accept(person);
                }
            }
        });
    }
}
