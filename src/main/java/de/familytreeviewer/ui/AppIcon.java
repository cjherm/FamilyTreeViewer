package de.familytreeviewer.ui;

import javafx.collections.ListChangeListener;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Setzt das App-Icon an jedes Fenster der Anwendung (Titelleiste, Taskleiste, Alt+Tab).
 * Die PNGs erzeugt {@code gradle generateIcons} aus {@code packaging/icon.svg}; Windows wählt
 * daraus die passende Größe.
 */
public final class AppIcon {

    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256};
    private static List<Image> icons;

    private AppIcon() {
    }

    /** Setzt das Icon an jedes Fenster, sobald es angezeigt wird; einmal beim Programmstart aufrufen. */
    public static void install() {
        icons = load();
        if (icons.isEmpty()) {
            return;
        }
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(AppIcon::apply);
            }
        });
        List.copyOf(Window.getWindows()).forEach(AppIcon::apply);
    }

    /** Setzt das Icon an ein Fenster, das noch keines hat (auch vor dem Anzeigen möglich). */
    public static void apply(Window window) {
        if (window instanceof Stage stage && icons != null && stage.getIcons().isEmpty()) {
            stage.getIcons().setAll(icons);
        }
    }

    /** Das Logo in der größten Auflösung (256 px), z. B. für das Hauptmenü; {@code null}, wenn es fehlt. */
    static Image logo() {
        try (InputStream in = AppIcon.class.getResourceAsStream("/de/familytreeviewer/icon/icon-256.png")) {
            return in == null ? null : new Image(in);
        } catch (IOException e) {
            return null;
        }
    }

    private static List<Image> load() {
        List<Image> result = new ArrayList<>();
        for (int size : SIZES) {
            try (InputStream in = AppIcon.class.getResourceAsStream("/de/familytreeviewer/icon/icon-" + size + ".png")) {
                if (in != null) {
                    result.add(new Image(in));
                }
            } catch (IOException e) {
                // Ohne Icon weiterarbeiten: Windows zeigt dann das Standardsymbol.
            }
        }
        return result;
    }
}
