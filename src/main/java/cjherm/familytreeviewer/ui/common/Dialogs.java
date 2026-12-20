package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.log.LogFiles;
import cjherm.familytreeviewer.texts.Texts;

import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.OptionalInt;

/**
 * Uniform messages and questions: every alert of the program goes through here.
 * <p>
 * Wording rules (agreed with the user): the window title names the area ("Save", "Update"), the header is one
 * sentence with the question or what happened, the text says what follows and what to do now; buttons are named
 * after their action, "Cancel" changes nothing; error messages say whether anything is lost; no jargon.
 */
public final class Dialogs {

    /** One answer of {@link #choose}: a large button with its action and a line explaining what happens. */
    public record Choice(String action, String explanation) {
    }

    /** Buttons of actions that lose data (delete, remove, discard): shown red instead of brass. */
    private static final Set<ButtonType> DANGEROUS = Collections.newSetFromMap(new WeakHashMap<>());

    /** Width at which the explanation of a large answer button wraps. */
    private static final double COMMAND_LINK_TEXT_WIDTH = 460;

    private Dialogs() {
    }

    /** Button "Cancel"; also chosen when the window is closed. */
    public static ButtonType cancelButton() {
        return new ButtonType(Texts.get("common.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    /** Button "Close" for messages that offer another action besides closing; also chosen when the window is closed. */
    public static ButtonType closeButton() {
        return new ButtonType(Texts.get("common.close"), ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    /** A button with its own text; {@code data} decides its place and whether closing the window chooses it. */
    public static ButtonType button(String text, ButtonBar.ButtonData data) {
        return new ButtonType(text, data);
    }

    /**
     * Gives a dialog the leather head of the book look: its header text (or, without one, its title) embossed in
     * brass, kept up to date when the text changes. Call it after setting title and header text.
     *
     * @param extras shown at the right end of the head (e.g. undo/redo buttons)
     */
    public static void bookHeader(Dialog<?> dialog, Node... extras) {
        dialog.setGraphic(null);
        dialog.getDialogPane().setHeader(BookParts.dialogHeader(null, Bindings.createStringBinding(
                () -> dialog.getHeaderText() != null && !dialog.getHeaderText().isBlank()
                        ? dialog.getHeaderText() : dialog.getTitle(),
                dialog.headerTextProperty(), dialog.titleProperty()), null, extras));
    }

    /**
     * A button for an action that loses data (delete, remove, discard): like {@link #button}, but shown red, so it
     * does not look like the normal main action.
     */
    public static ButtonType dangerButton(String text, ButtonBar.ButtonData data) {
        ButtonType button = new ButtonType(text, data);
        DANGEROUS.add(button);
        return button;
    }

    /**
     * Shows a question and waits for the answer.
     *
     * @param owner   owner window, or {@code null}
     * @param buttons buttons; one of them should be {@link ButtonBar.ButtonData#CANCEL_CLOSE}
     * @return the chosen button; the cancel button when the window is closed
     */
    public static ButtonType ask(Window owner, Alert.AlertType type, String title, String header, String text,
                                 ButtonType... buttons) {
        return show(new Alert(type, text, buttons), owner, title, header, buttons);
    }

    /**
     * Shows a question with own content (e.g. a wrapping text and a list) and waits for the answer.
     *
     * @see #ask(Window, Alert.AlertType, String, String, String, ButtonType...)
     */
    /**
     * Like {@link #ask(Window, Alert.AlertType, String, String, String, ButtonType...)}, but {@code safe} is the
     * default button and has the focus, so an accidental Enter takes it (for questions that can lose data).
     */
    public static ButtonType askSafely(Window owner, Alert.AlertType type, String title, String header, String text,
                                       ButtonType safe, ButtonType... buttons) {
        Alert alert = new Alert(type, text, buttons);
        for (ButtonType button : buttons) {
            if (alert.getDialogPane().lookupButton(button) instanceof Button b) {
                b.setDefaultButton(button == safe);
                if (button == safe) {
                    alert.setOnShown(e -> b.requestFocus());
                }
            }
        }
        return show(alert, owner, title, header, buttons);
    }

    public static ButtonType ask(Window owner, Alert.AlertType type, String title, String header, Node content,
                                 ButtonType... buttons) {
        Alert alert = new Alert(type, "", buttons);
        alert.getDialogPane().setContent(content);
        return show(alert, owner, title, header, buttons);
    }

    /**
     * Asks a question whose answers need explaining: each answer is a large button with its action and a line
     * below it saying what happens (like the command links of Windows); "Cancel" stays in the button bar.
     *
     * @param text the situation, shown above the answers
     * @return the index of the chosen answer, or empty on "Cancel"
     */
    public static OptionalInt choose(Window owner, Alert.AlertType type, String title, String header, String text,
                                     List<Choice> choices) {
        List<ButtonType> types = new ArrayList<>();
        for (Choice choice : choices) {
            types.add(new ButtonType(choice.action(), ButtonBar.ButtonData.OTHER));
        }
        ButtonType cancel = cancelButton();
        List<ButtonType> all = new ArrayList<>(types);
        all.add(cancel);
        Alert alert = new Alert(type, "", all.toArray(ButtonType[]::new));

        Label situation = new Label(text);
        situation.setWrapText(true);
        VBox content = new VBox(8, situation);
        content.setMaxWidth(520);
        for (int i = 0; i < choices.size(); i++) {
            // the real buttons stay hidden in the button bar; the large ones fire them, so the alert closes normally
            Button hidden = (Button) alert.getDialogPane().lookupButton(types.get(i));
            hidden.setVisible(false);
            hidden.setManaged(false);
            content.getChildren().add(commandLink(choices.get(i), hidden));
        }
        alert.getDialogPane().setContent(content);
        ButtonType result = show(alert, owner, title, header, all.toArray(ButtonType[]::new));
        int index = types.indexOf(result);
        return index < 0 ? OptionalInt.empty() : OptionalInt.of(index);
    }

    private static Button commandLink(Choice choice, Button target) {
        VBox lines = new VBox(2, Styles.bold(choice.action()));
        if (!choice.explanation().isEmpty()) {
            Label explanation = Styles.hint(choice.explanation());
            explanation.setPrefWidth(COMMAND_LINK_TEXT_WIDTH);
            lines.getChildren().add(explanation);
        }
        Button button = Styles.style(new Button() {
            @Override
            protected double computePrefHeight(double width) {
                // asked without a width, the wrapping graphic is measured at almost none (one letter per line),
                // which made these buttons hundreds of pixels high: measure at the button's own width instead
                return super.computePrefHeight(width < 0 ? prefWidth(-1) : width);
            }
        }, "command-link");
        button.setGraphic(lines);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAccessibleText(choice.action());
        button.setOnAction(e -> target.fire());
        return button;
    }

    private static ButtonType show(Alert alert, Window owner, String title, String header, ButtonType[] buttons) {
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        // the book look: leather head with a round symbol instead of Modena's header and picture
        alert.setGraphic(null);
        alert.getDialogPane().setHeader(BookParts.dialogHeader(BookParts.symbol(symbol(alert.getAlertType(), buttons)),
                header != null && !header.isBlank() ? header : title, null));
        for (ButtonType type : buttons) {
            if (DANGEROUS.contains(type) && alert.getDialogPane().lookupButton(type) instanceof Button button) {
                button.getStyleClass().add("danger-button");
            }
        }
        return alert.showAndWait().orElse(fallback(buttons));
    }

    /** The symbol for the head: red "!" for errors and for questions with a dangerous answer. */
    private static BookParts.Symbol symbol(Alert.AlertType type, ButtonType[] buttons) {
        for (ButtonType button : buttons) {
            if (DANGEROUS.contains(button)) {
                return BookParts.Symbol.DANGER;
            }
        }
        return switch (type) {
            case ERROR -> BookParts.Symbol.DANGER;
            case WARNING -> BookParts.Symbol.WARNING;
            case CONFIRMATION -> BookParts.Symbol.QUESTION;
            default -> BookParts.Symbol.INFO;
        };
    }

    /**
     * Error message with an understandable text for the exception (see {@link ErrorText}). If the program has no
     * such text, the message points to the log file and offers to open its folder.
     *
     * @param titleKey   text key of the window title
     * @param headerKey  text key of the header, filled with {@code headerArgs}
     */
    public static void error(Window owner, Exception e, String titleKey, String headerKey, Object... headerArgs) {
        failure(owner, e, titleKey, Texts.get(headerKey, headerArgs), ErrorText.of(e));
    }

    /**
     * Error message with own texts; logged like {@link #error}. If {@code buttons} is empty, the message has "OK"
     * (or "Open log folder" and "Close" for an unexpected error).
     *
     * @return the chosen button
     */
    public static ButtonType failure(Window owner, Exception e, String titleKey, String header, String text,
                                     ButtonType... buttons) {
        // every error the user sees is in the log too (with the stack trace); the key keeps the log English and
        // free of personal data
        Log.error("ui", "Error shown: " + titleKey, e);
        ButtonType openLogs = null;
        if (buttons.length == 0) {
            if (ErrorText.isUnexpected(e)) {
                openLogs = button(Texts.get("common.openLogFolder"), ButtonBar.ButtonData.LEFT);
                buttons = new ButtonType[] {openLogs, closeButton()};
            } else {
                buttons = new ButtonType[] {ButtonType.OK};
            }
        }
        ButtonType result = ask(owner, Alert.AlertType.ERROR, Texts.get(titleKey), header, text, buttons);
        if (result == openLogs) {
            openLogFolder(owner);
        }
        return result;
    }

    /** Opens the folder with the log files in Explorer (created if missing, so it can always be opened). */
    public static void openLogFolder(Window owner) {
        try {
            Files.createDirectories(LogFiles.directory());
            Browser.openFile(LogFiles.directory());
        } catch (IOException | RuntimeException e) {
            Log.error("ui", "Error shown: settings.openLogFolderFailed", e);
            ask(owner, Alert.AlertType.ERROR, Texts.get("settings.logs"), Texts.get("settings.openLogFolderFailed"),
                    Texts.get("settings.logFolderAt", LogFiles.directory()), ButtonType.OK);
        }
    }

    private static ButtonType fallback(ButtonType[] buttons) {
        for (ButtonType b : buttons) {
            if (b.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) {
                return b;
            }
        }
        return ButtonType.CANCEL;
    }
}
