package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.layout.GridPane;

/** The two-column grid of the settings dialog: label on the left, control on the right, or one wide row. */
final class SettingsGrid {

    private final GridPane grid = new GridPane();
    private int row;
    /** Entry of the manual for the rows being added. */
    private String entry;

    SettingsGrid() {
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
    }

    GridPane pane() {
        return grid;
    }

    /** Heading of a section; from the second section on with a separator line above it. */
    void section(String title) {
        if (row > 0) {
            wide(new Separator());
        }
        wide(Styles.label(title, "dialog-section"));
    }

    /** The entry of the manual that explains the rows added from now on. */
    void help(String entry) {
        this.entry = entry;
    }

    private Node explained(Node node) {
        return entry == null ? node : Help.on(node, entry);
    }

    /** A row over both columns. */
    void wide(Node node) {
        grid.add(explained(node), 0, row++, 2, 1);
    }

    void hint(String text) {
        wide(Styles.hint(text));
    }

    void row(String label, Node value) {
        grid.add(explained(new Label(label)), 0, row);
        grid.add(explained(value), 1, row++);
    }

    /** An editable number field. */
    static Spinner<Integer> spinner(int min, int max, int value) {
        Spinner<Integer> spinner = new Spinner<>();
        spinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(min, max, value));
        spinner.setEditable(true);
        spinner.setPrefWidth(100);
        return spinner;
    }

    /** The typed value (also if Enter was not pressed), limited to the range. */
    static int input(Spinner<Integer> spinner, int min, int max) {
        try {
            int value = Integer.parseInt(spinner.getEditor().getText().trim());
            return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException e) {
            return spinner.getValue();
        }
    }
}
