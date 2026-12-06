package de.familytreeviewer;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class FamilyTreeViewerApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Label label = new Label("Hallo Welt!");
        label.setStyle("-fx-font-size: 32px; -fx-font-weight: bold;");

        stage.setTitle("FamilyTreeViewer");
        stage.setScene(new Scene(new StackPane(label), 400, 200));
        stage.show();
    }
}
