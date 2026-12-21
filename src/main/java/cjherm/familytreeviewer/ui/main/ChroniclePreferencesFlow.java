package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChroniclePreferences;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.ui.settings.ChroniclePreferencesDialog;
import javafx.stage.Window;

/** Reading and changing the Chronicle Preferences of the open chronicle. */
final class ChroniclePreferencesFlow {

    private ChroniclePreferencesFlow() {
    }

    /**
     * The chronicle's preferences; what it does not store itself (a new chronicle, or one from before 2026-12-21)
     * comes from the values last chosen, which were the program's name day settings before.
     */
    static ChroniclePreferences of(FamilyTree tree) {
        return tree.getPreferences(AppSettings.getChroniclePreferenceDefaults());
    }

    /**
     * Shows the Chronicle Preferences and stores a change in the chronicle (one undo step). The choice also becomes
     * the default for chronicles that do not store their own.
     *
     * @return {@code true} if the chronicle changed
     */
    static boolean edit(Window owner, FamilyTree tree) {
        ChroniclePreferences current = of(tree);
        return ChroniclePreferencesDialog.show(owner, current, tree.countNameDays()).map(choice -> {
            AppSettings.setChroniclePreferenceDefaults(choice.preferences());
            if (choice.preferences().equals(current) && !choice.removeNameDays()) {
                return false; // nothing changed: the file stays as it is
            }
            boolean changed = tree.setPreferences(choice.preferences(), choice.removeNameDays());
            Log.info("settings", "Chronicle Preferences: " + choice.preferences()
                    + (choice.removeNameDays() ? ", name days removed" : ""));
            return changed;
        }).orElse(false);
    }
}
