package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.texts.Texts;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.text.BreakIterator;
import java.util.Locale;

/**
 * A wrapped text that looks like a label but can be marked with the mouse (drag, double-click for a word,
 * triple-click for everything, Shift+click) and copied with Ctrl+C or the context menu. A read-only text area
 * would not grow with its text.
 */
public final class SelectableText extends TextFlow {

    private final String content;
    /** Behind the letters; not managed, so it does not take part in the text's layout. */
    private final Path highlight = Styles.style(new Path(), "text-selection");
    private final MenuItem copy = new MenuItem(Texts.get("selectableText.copy"));
    private final ContextMenu menu;
    /** Where marking started and where it ends now; equal without a marked part. */
    private int anchor;
    private int caret;

    /** @param styleClass style class of the text (font and {@code -fx-fill}) */
    public SelectableText(String content, String styleClass) {
        this.content = content;
        highlight.setManaged(false);
        highlight.setMouseTransparent(true);
        getChildren().addAll(highlight, Styles.style(new Text(content), styleClass));
        setCursor(Cursor.TEXT);

        copy.setOnAction(e -> copy());
        MenuItem selectAll = new MenuItem(Texts.get("selectableText.selectAll"));
        selectAll.setOnAction(e -> select(0, content.length()));
        menu = new ContextMenu(copy, selectAll);
        setOnContextMenuRequested(e -> {
            requestFocus();
            copy.setDisable(selectedText().isEmpty());
            menu.show(this, e.getScreenX(), e.getScreenY());
            e.consume();
        });

        addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 1) {
                select(anchor, indexAt(e));
            }
        });
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (Shortcuts.of(KeyCode.C).match(e)) {
                copy();
                e.consume();
            } else if (Shortcuts.of(KeyCode.A).match(e)) {
                select(0, content.length());
                e.consume();
            }
        });
        focusedProperty().addListener((obs, old, focused) -> {
            // not when only the window loses the focus (e.g. to paste the text elsewhere)
            if (!focused && getScene() != null && getScene().getFocusOwner() != this) {
                select(caret, caret);
            }
        });
    }

    private void pressed(MouseEvent e) {
        e.consume(); // a scroll pane around it would take the focus, and with it Ctrl+C and the marked part
        menu.hide();
        if (e.getButton() != MouseButton.PRIMARY) {
            return;
        }
        requestFocus();
        int index = indexAt(e);
        if (e.getClickCount() == 2) {
            int[] word = wordAt(content, index, Texts.locale());
            select(word[0], word[1]);
        } else if (e.getClickCount() > 2) {
            select(0, content.length());
        } else {
            select(e.isShiftDown() ? anchor : index, index);
        }
    }

    private int indexAt(MouseEvent e) {
        int index = hitTest(new Point2D(e.getX(), e.getY())).getInsertionIndex();
        return Math.max(0, Math.min(content.length(), index));
    }

    /** Start and end of the word (or the gap between two words) at the index. */
    static int[] wordAt(String text, int index, Locale locale) {
        if (text.isEmpty()) {
            return new int[] {0, 0};
        }
        BreakIterator words = BreakIterator.getWordInstance(locale);
        words.setText(text);
        int end = words.following(Math.min(index, text.length() - 1));
        return new int[] {words.previous(), end};
    }

    private void select(int from, int to) {
        anchor = from;
        caret = to;
        showSelection();
    }

    String selectedText() {
        return content.substring(Math.min(anchor, caret), Math.max(anchor, caret));
    }

    private void copy() {
        String selected = selectedText();
        if (!selected.isEmpty()) {
            ClipboardContent clipboard = new ClipboardContent();
            clipboard.putString(selected);
            Clipboard.getSystemClipboard().setContent(clipboard);
        }
    }

    private void showSelection() {
        if (anchor == caret) {
            highlight.getElements().clear();
        } else {
            highlight.getElements().setAll(rangeShape(Math.min(anchor, caret), Math.max(anchor, caret)));
        }
    }

    /** The lines may break elsewhere now. */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        showSelection();
    }
}
