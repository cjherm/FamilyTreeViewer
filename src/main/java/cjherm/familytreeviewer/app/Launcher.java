package cjherm.familytreeviewer.app;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.log.Logging;
import cjherm.familytreeviewer.texts.Texts;

import java.util.Locale;

/**
 * Entry point of the application.
 * <p>
 * Deliberately not a subclass of {@link javafx.application.Application}: this way JavaFX
 * also starts when it is on the classpath instead of the module path (as in the jpackage
 * build).
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        // one log file per start; never stops the program
        Logging.start(new Logging.Setup(AppSettings.getMaxLogFiles(), AppSettings.isDetailedLogging(),
                AppVersion.version(), AppVersion.built(), AppSettings::summary));
        // The chosen language decides all texts; its locale also sets the standard dialog
        // buttons and the context menu in text fields, independent of the Windows language.
        Texts.use(AppSettings.getLanguage());
        Locale.setDefault(Texts.locale());
        FamilyTreeViewerApp.main(args);
    }
}
