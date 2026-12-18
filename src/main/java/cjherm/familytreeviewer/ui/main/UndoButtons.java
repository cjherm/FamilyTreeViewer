package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.HistoryButtons;
import cjherm.familytreeviewer.ui.common.Shortcuts;
import cjherm.familytreeviewer.ui.format.EditText;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;

/** The "Undo" and "Redo" buttons of the toolbar; the tooltip names the step. */
final class UndoButtons {

    final Button undo = HistoryButtons.undo();
    final Button redo = HistoryButtons.redo();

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
}
