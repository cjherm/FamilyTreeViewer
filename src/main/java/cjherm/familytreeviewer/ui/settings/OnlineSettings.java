package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ToggleSwitch;
import cjherm.familytreeviewer.update.Updater;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/**
 * "Online functions" at the bottom: the main switch turns all of them off or all of them on at once; switched
 * off, the single functions cannot be ticked (see {@code Http.Feature}).
 */
final class OnlineSettings implements SettingsSection {

    private final ToggleSwitch onlineAllowed = new ToggleSwitch(Texts.get("settings.onlineAllowed"));
    private final CheckBox onlineMap = new CheckBox(Texts.get("settings.onlineMap"));
    private final CheckBox placeSearch = new CheckBox(Texts.get("settings.placeSearch"));
    private final CheckBox autoUpdateCheck = new CheckBox(Texts.get("settings.autoUpdateCheck"));
    private final Runnable checkForUpdates;

    /** @param checkForUpdates the "Check for updates …" button */
    OnlineSettings(Runnable checkForUpdates) {
        this.checkForUpdates = checkForUpdates;
    }

    @Override
    public void addTo(SettingsGrid grid) {
        boolean updates = Updater.isAvailable();
        onlineAllowed.setSelected(AppSettings.isOnlineAllowed());
        onlineMap.setSelected(AppSettings.isOnlineMap());
        placeSearch.setSelected(AppSettings.isPlaceSearch());
        autoUpdateCheck.setSelected(AppSettings.isAutoUpdateCheck());
        onlineAllowed.selectedProperty().addListener((obs, was, allowed) -> {
            onlineMap.setSelected(allowed);
            placeSearch.setSelected(allowed);
            autoUpdateCheck.setSelected(allowed && updates);
        });
        BooleanBinding offline = onlineAllowed.selectedProperty().not();
        onlineMap.disableProperty().bind(offline);
        // the place search only serves the map
        placeSearch.disableProperty().bind(offline.or(onlineMap.selectedProperty().not()));
        autoUpdateCheck.disableProperty().bind(offline.or(Bindings.createBooleanBinding(() -> !updates)));
        Button checkUpdates = new Button(Texts.get("settings.checkUpdates"));
        checkUpdates.setMinWidth(Region.USE_PREF_SIZE);
        checkUpdates.disableProperty().bind(offline.or(Bindings.createBooleanBinding(() -> !updates)));
        checkUpdates.setOnAction(e -> checkForUpdates.run());

        grid.help("settings-online");
        grid.section(Texts.get("settings.online"));
        grid.wide(onlineAllowed);
        grid.wide(onlineMap);
        grid.wide(placeSearch);
        HBox updateRow = new HBox(12, autoUpdateCheck, checkUpdates);
        grid.help("updates");
        updateRow.setAlignment(Pos.CENTER_LEFT);
        grid.wide(updateRow);
        grid.help("settings-online");
        if (!updates) {
            grid.hint(Texts.get("settings.updatesUnavailable"));
        }
        grid.hint(Texts.get("settings.onlineHint"));
    }

    @Override
    public void save() {
        if (Updater.isAvailable()) {
            AppSettings.setAutoUpdateCheck(autoUpdateCheck.isSelected());
        }
        AppSettings.setOnlineAllowed(onlineAllowed.isSelected());
        AppSettings.setOnlineMap(onlineMap.isSelected());
        AppSettings.setPlaceSearch(placeSearch.isSelected());
    }
}
