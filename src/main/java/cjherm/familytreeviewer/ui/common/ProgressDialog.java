package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.update.Updater;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.concurrent.atomic.AtomicBoolean;

/** Small window with a progress bar and "Cancel" that runs a piece of work in the background. */
public final class ProgressDialog {

    /** The work; it reports its progress and stops early when the user cancels. */
    public interface Work<T> {
        T run(Updater.Progress progress) throws Exception;
    }

    private ProgressDialog() {
    }

    /**
     * Runs {@code work} in the background and waits for it while the window is shown.
     *
     * @return the result, or {@code null} if the user cancelled
     * @throws Exception what the work threw
     */
    public static <T> T run(Window owner, String title, String text, Work<T> work) throws Exception {
        AtomicBoolean cancelled = new AtomicBoolean();
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.run(new Updater.Progress() {
                    @Override
                    public void update(long done, long total) {
                        if (total > 0) {
                            updateProgress(done, total);
                            updateMessage(Texts.get("update.progress", megabytes(done), megabytes(total)));
                        }
                    }

                    @Override
                    public boolean cancelled() {
                        return cancelled.get();
                    }
                });
            }
        };

        Stage stage = new Stage();
        if (owner != null) {
            stage.initOwner(owner);
            stage.initModality(Modality.WINDOW_MODAL);
        } else {
            stage.initModality(Modality.APPLICATION_MODAL);
        }
        stage.setTitle(title);
        stage.setResizable(false);
        ProgressBar bar = new ProgressBar();
        bar.setPrefWidth(380);
        bar.progressProperty().bind(task.progressProperty());
        Label detail = Styles.hint("");
        detail.textProperty().bind(task.messageProperty());
        Button cancel = new Button(Texts.get("common.cancel"));
        Runnable doCancel = () -> {
            cancelled.set(true);
            task.cancel(true);
        };
        cancel.setOnAction(e -> doCancel.run());
        stage.setOnCloseRequest(e -> {
            e.consume();
            doCancel.run();
        });
        // built like the other dialogs: leather head with the title, paper body, button bar below
        HBox buttons = Styles.style(new HBox(cancel), "dialog-button-bar");
        buttons.setAlignment(Pos.CENTER_RIGHT);
        VBox body = new VBox(10, new Label(text), bar, detail);
        body.setPadding(new Insets(18, 26, 14, 26));
        VBox root = new VBox(BookParts.dialogHeader(null, title, null), body, buttons);
        stage.setScene(new Scene(root));

        task.setOnSucceeded(e -> stage.close());
        task.setOnFailed(e -> stage.close());
        task.setOnCancelled(e -> stage.close());
        Background.threads("progress", "ui").newThread(task).start();
        stage.showAndWait();

        if (cancelled.get() || task.isCancelled()) {
            return null;
        }
        if (task.getException() instanceof Exception e) {
            throw e;
        }
        if (task.getException() != null) {
            throw new IllegalStateException(task.getException());
        }
        return task.getValue();
    }

    private static String megabytes(long bytes) {
        return String.format(Texts.locale(), "%.1f", bytes / 1_048_576.0);
    }
}
