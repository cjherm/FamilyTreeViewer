package cjherm.familytreeviewer.ui.settings;

/**
 * One section of the settings dialog: adds its rows to the dialog and saves its values on OK. A new setting
 * goes into the matching section, a new topic becomes a new section in {@link SettingsDialog}.
 */
interface SettingsSection {

    /** Adds the heading and the rows. */
    void addTo(SettingsGrid grid);

    /** Stores the values on OK; may show dialogs (e.g. errors). */
    void save();
}
