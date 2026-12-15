package de.familytreeviewer.ui;

import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.function.Consumer;

/**
 * Der Stammbaum ({@link FamilyTreeView}) im eigenen, großen Fenster, z. B. für einen zweiten
 * Bildschirm. Klicks stellen Personen nur hier in die Mitte; das Hauptfenster bleibt, wie es ist.
 */
class FamilyTreeWindow {

    private final Stage stage = new Stage();
    private final FamilyTreeView view;

    /**
     * @param jumpTo zeigt eine Person im Hauptfenster an
     */
    FamilyTreeWindow(Window owner, FamilyTree tree, ImageActions images, Consumer<Person> jumpTo) {
        view = new FamilyTreeView(tree, images, jumpTo, false);
        view.setOnCenterChanged(person ->
                stage.setTitle(person == null ? "Stammbaum" : "Stammbaum – " + person.getFullName()));

        stage.initOwner(owner);
        stage.setTitle("Stammbaum");

        Button close = new Button("Schließen");
        close.setCancelButton(true);
        close.setOnAction(e -> stage.close());
        HBox bottom = new HBox(close);
        bottom.setAlignment(Pos.CENTER_RIGHT);
        bottom.setPadding(new Insets(10));

        stage.setScene(new Scene(new BorderPane(view, null, null, bottom, null), 1100, 800));
    }

    /** Zeigt das Fenster mit der Person in der Mitte (bzw. holt es nach vorn). */
    void show(Person person) {
        stage.show();
        stage.toFront();
        view.show(person);
    }

    boolean isShowing() {
        return stage.isShowing();
    }

    /** Neu aufbauen, z. B. nachdem Personen oder Porträts geändert wurden. */
    void refresh() {
        view.refresh();
    }
}
