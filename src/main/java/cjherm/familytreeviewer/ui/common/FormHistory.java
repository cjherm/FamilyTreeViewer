package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.texts.Texts;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Undo and redo inside one form (e.g. the person edit dialog), only for the changes made since it was opened; the
 * history ends with the form (user's wish 2026-12-18). It works with snapshots: {@code capture} returns the whole
 * input as a value with {@code equals}, {@code restore} puts such a value back.
 * <p>
 * A step is recorded when typing pauses, before a click or a change of focus, and after a button or click did
 * something; so each typed word or group, each ticked box and each added or removed row is a step of its own.
 * Ctrl+Z and Ctrl+Y (also Ctrl+Shift+Z) work on the whole form, also inside text fields.
 *
 * @param <S> a snapshot of the form's input
 */
public final class FormHistory<S> {

    private static final Duration TYPING_PAUSE = Duration.millis(700);

    private final Supplier<S> capture;
    private final Consumer<S> restore;
    private final Deque<S> undoStack = new ArrayDeque<>();
    private final Deque<S> redoStack = new ArrayDeque<>();
    private final PauseTransition typing = new PauseTransition(TYPING_PAUSE);
    private final Button undo = HistoryButtons.undo();
    private final Button redo = HistoryButtons.redo();
    private Runnable onChange = () -> { };
    private S current;
    private boolean restoring;
    /** Typed since the last step (not recorded yet). */
    private boolean pending;

    /**
     * Starts the history with the form as it is now.
     *
     * @param root the form; its key and mouse events decide when steps are recorded
     */
    public FormHistory(Node root, Supplier<S> capture, Consumer<S> restore) {
        this.capture = capture;
        this.restore = restore;
        current = capture.get();
        typing.setOnFinished(e -> record());
        undo.setOnAction(e -> undo());
        redo.setOnAction(e -> redo());
        undo.getTooltip().setText(Texts.get("main.undo", Shortcuts.of(KeyCode.Z).getDisplayText()));
        redo.getTooltip().setText(Texts.get("main.redo", Shortcuts.of(KeyCode.Y).getDisplayText()));

        root.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (Shortcuts.of(KeyCode.Z).match(e)) {
                e.consume(); // instead of the text field's own undo
                undo();
            } else if (Shortcuts.of(KeyCode.Y).match(e) || Shortcuts.withShift(KeyCode.Z).match(e)) {
                e.consume();
                redo();
            }
        });
        root.addEventHandler(KeyEvent.KEY_RELEASED, e -> {
            if (!restoring) {
                pending = true;
                typing.playFromStart();
                update();
            }
        });
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> record()); // typing before the click is a step of its own
        root.addEventHandler(ActionEvent.ACTION, e -> Platform.runLater(this::record));
        root.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> Platform.runLater(this::record));
        root.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                scene.focusOwnerProperty().addListener((o, before, now) -> record());
            }
        });
        update();
    }

    /** Called whenever the form changed (a new step, undo or redo), e.g. to save a draft. */
    public void setOnChange(Runnable onChange) {
        this.onChange = onChange;
    }

    public Button undoButton() {
        return undo;
    }

    public Button redoButton() {
        return redo;
    }

    /** Records the form as a step if it changed since the last one. */
    public void record() {
        if (restoring) {
            return;
        }
        typing.stop();
        pending = false;
        S now = capture.get();
        if (!now.equals(current)) {
            undoStack.push(current);
            current = now;
            redoStack.clear();
            onChange.run();
        }
        update();
    }

    private void undo() {
        record();
        if (undoStack.isEmpty()) {
            return;
        }
        redoStack.push(current);
        show(undoStack.pop());
    }

    private void redo() {
        record();
        if (redoStack.isEmpty()) {
            return;
        }
        undoStack.push(current);
        show(redoStack.pop());
    }

    private void show(S state) {
        current = state;
        restoring = true;
        try {
            restore.accept(state);
        } finally {
            restoring = false;
        }
        update();
        onChange.run();
    }

    private void update() {
        undo.setDisable(undoStack.isEmpty() && !pending);
        redo.setDisable(redoStack.isEmpty());
    }
}
