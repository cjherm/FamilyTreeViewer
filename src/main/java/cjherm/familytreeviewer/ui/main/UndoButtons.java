package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Shortcuts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.EditText;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.shape.SVGPath;

/** The "Undo" and "Redo" buttons of the toolbar; the tooltip names the step. */
final class UndoButtons {

    /** Curved arrow to the left (Material Icons "undo", Apache License 2.0). */
    private static final String UNDO_ICON = "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62"
            + "c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z";
    /** Curved arrow to the right (Material Icons "redo", Apache License 2.0). */
    private static final String REDO_ICON = "M18.4 10.6C16.55 8.99 14.15 8 11.5 8c-4.65 0-8.58 3.03-9.96 7.22"
            + "L3.9 16c1.05-3.19 4.05-5.5 7.6-5.5 1.95 0 3.73.72 5.12 1.88L13 16h9V7l-3.6 3.6z";

    final Button undo = historyButton(UNDO_ICON);
    final Button redo = historyButton(REDO_ICON);

    UndoButtons(Runnable onUndo, Runnable onRedo) {
        undo.setOnAction(e -> onUndo.run());
        redo.setOnAction(e -> onRedo.run());
    }

    /** Enables the buttons and names the steps in the tooltips. */
    void update(FamilyTree tree) {
        undo.setDisable(!tree.canUndo());
        String undoShortcut = Shortcuts.of(KeyCode.Z).getDisplayText();
        undo.getTooltip().setText(tree.canUndo()
                ? Texts.get("main.undoWhat", EditText.of(tree.getUndoDescription()), undoShortcut)
                : Texts.get("main.undo", undoShortcut));
        redo.setDisable(!tree.canRedo());
        String redoShortcut = Shortcuts.of(KeyCode.Y).getDisplayText();
        redo.getTooltip().setText(tree.canRedo()
                ? Texts.get("main.redoWhat", EditText.of(tree.getRedoDescription()), redoShortcut)
                : Texts.get("main.redo", redoShortcut));
    }

    private static Button historyButton(String icon) {
        SVGPath arrow = Styles.style(new SVGPath(), "edit-icon");
        arrow.setContent(icon);
        arrow.setScaleX(0.8);
        arrow.setScaleY(0.8);
        Button button = new Button();
        button.setGraphic(new Group(arrow));
        button.setTooltip(new Tooltip());
        button.setFocusTraversable(false);
        return button;
    }
}
