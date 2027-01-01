package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Shortcuts;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;

import java.util.function.BooleanSupplier;

/** The "Chronicle" button left of the person search, with the commands of the former menu bar. */
final class ChronicleMenu {

    /** What the menu items do. */
    record Actions(Runnable newFile, Runnable open, Runnable save, Runnable saveAs, Runnable importChronicle,
                   Runnable restoreBackup, BooleanSupplier hasBackups, Runnable export,
                   Runnable exportPdf, BooleanSupplier hasPersons,
                   Runnable addMedia, Runnable onThisDay, Runnable chroniclePreferences, Runnable settings, Runnable manual, Runnable about,
                   Runnable exit) {
    }

    private final MenuButton button = new MenuButton(Texts.get("menu.chronik"));
    private final MenuItem saveItem;

    ChronicleMenu(Actions actions) {
        MenuItem newItem = item("menu.new", Shortcuts.of(KeyCode.N), actions.newFile());
        saveItem = item("save.save", Shortcuts.of(KeyCode.S), actions.save());
        MenuItem restoreItem = item("menu.restoreBackup", null, actions.restoreBackup());
        MenuItem pdfItem = item("menu.exportPdf", null, actions.exportPdf());
        MenuItem onThisDayItem = item("menu.onThisDay", null, actions.onThisDay());
        // only while the chronicle has backups or persons; checked whenever the menu opens
        button.setOnShowing(e -> {
            restoreItem.setDisable(!actions.hasBackups().getAsBoolean());
            pdfItem.setDisable(!actions.hasPersons().getAsBoolean());
            onThisDayItem.setDisable(!actions.hasPersons().getAsBoolean());
        });

        button.setFocusTraversable(false);
        button.getItems().addAll(
                newItem,
                item("menu.open", Shortcuts.of(KeyCode.O), actions.open()),
                saveItem,
                item("menu.saveAs", Shortcuts.withShift(KeyCode.S), actions.saveAs()),
                item("menu.importChronicle", null, actions.importChronicle()),
                restoreItem,
                item("menu.exportGedcom", Shortcuts.of(KeyCode.E), actions.export()),
                pdfItem,
                new SeparatorMenuItem(),
                item("media.add", null, actions.addMedia()),
                onThisDayItem,
                new SeparatorMenuItem(),
                item("menu.chroniclePreferences", null, actions.chroniclePreferences()),
                item("menu.settings", null, actions.settings()),
                item("manual.title", null, actions.manual()),
                item("about.menu", null, actions.about()),
                new SeparatorMenuItem(),
                item("start.exit", null, actions.exit()));
    }

    MenuButton button() {
        return button;
    }

    /** "Save" is only enabled while there are unsaved changes. */
    void setSaveEnabled(boolean enabled) {
        saveItem.setDisable(!enabled);
    }

    /** Shortcuts: a menu button does not register those of its items itself (unlike a menu bar). */
    void registerShortcuts(Scene scene) {
        for (MenuItem item : button.getItems()) {
            if (item.getAccelerator() != null) {
                scene.getAccelerators().put(item.getAccelerator(), () -> {
                    if (!item.isDisable()) {
                        item.fire();
                    }
                });
            }
        }
    }

    /** A menu item with the text of {@code key}; the log names the key, so it stays English. */
    private static MenuItem item(String key, KeyCombination accelerator, Runnable action) {
        MenuItem item = new MenuItem(Texts.get(key));
        item.setAccelerator(accelerator);
        item.setOnAction(e -> {
            Log.info("ui", "Menu: " + key);
            action.run();
        });
        return item;
    }
}
