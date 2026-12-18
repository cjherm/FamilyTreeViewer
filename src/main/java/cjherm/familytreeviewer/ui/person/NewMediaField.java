package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * "Media" in the person edit dialog: how many media the person already has, plus "Add …" for new files that
 * are only copied into the chronicle on OK.
 */
final class NewMediaField extends VBox {

    private final List<File> files = new ArrayList<>();
    private final Label label = new Label();
    private final int existing;

    /**
     * @param existing number of media the person is already linked to
     * @param window   the dialog's window, for the file chooser
     */
    NewMediaField(int existing, Supplier<Window> window) {
        super(4);
        this.existing = existing;
        Button add = new Button(Texts.get("media.add"));
        add.setOnAction(e -> {
            files.addAll(ChronicleFileChooser.showMediaDialog(window.get()));
            update();
        });
        label.setWrapText(true);
        update();
        getChildren().addAll(add, label);
    }

    void saveDraft(EditDraft draft, String key) {
        draft.put(key + ".count", files.size());
        for (int i = 0; i < files.size(); i++) {
            draft.put(key + "." + i, files.get(i).getAbsolutePath());
        }
    }

    /** The saved files that still exist. */
    void loadDraft(EditDraft draft, String key) {
        List<File> chosen = new ArrayList<>();
        for (int i = 0; i < draft.count(key + ".count"); i++) {
            File file = new File(draft.text(key + "." + i));
            if (file.isFile()) {
                chosen.add(file);
            }
        }
        restore(chosen);
    }

    /** Puts back the chosen files (undo). */
    void restore(List<File> chosen) {
        files.clear();
        files.addAll(chosen);
        update();
    }

    /** The chosen files, in the order they were chosen. */
    List<File> files() {
        return List.copyOf(files);
    }

    private void update() {
        String text = existing == 0 ? Texts.get("personEdit.noMedia")
                : Texts.get("personEdit.mediaLinked", Texts.count("count.mediaFiles", existing));
        if (!files.isEmpty()) {
            text += " " + Texts.get("personEdit.newMedia", files.size(),
                    String.join(", ", files.stream().map(File::getName).toList()));
            if (files.stream().anyMatch(f -> MediaType.of(f.getName()) == MediaType.IMAGE)) {
                text += "\n" + Texts.get("personEdit.tagAfterOk");
            }
        }
        label.setText(text);
        Styles.style(label, Styles.SECONDARY);
    }
}
