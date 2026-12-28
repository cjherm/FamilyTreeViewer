package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.MediaType;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Preview pictures of videos: JavaFX has no thumbnails for videos, so a muted player jumps a moment into the video
 * and the shown frame is photographed. Cached per file (media files never change); a video that cannot be played
 * simply gets no picture.
 */
final class VideoFrames {

    /** Where the picture is taken: a moment in, past black first frames, but at most the middle of short videos. */
    private static final Duration AT = Duration.seconds(1);
    /** Time for the frame to be drawn after the jump. */
    private static final Duration SETTLE = Duration.millis(200);
    /** Give up when the video does not get ready (e.g. an unsupported format). */
    private static final Duration GIVE_UP = Duration.seconds(15);

    private final Map<String, Image> frames = new HashMap<>();
    /** Waiting callers per file while its picture is being taken. */
    private final Map<String, List<Consumer<Image>>> waiting = new HashMap<>();

    /**
     * Calls {@code done} on the FX thread with the picture of the video, at most {@code width} wide; at once if
     * it is known, never if the video cannot be played.
     */
    void frame(String file, Path path, double width, Consumer<Image> done) {
        Image known = frames.get(file);
        if (known != null) {
            done.accept(known);
            return;
        }
        List<Consumer<Image>> callers = waiting.get(file);
        if (callers != null) {
            callers.add(done);
            return;
        }
        callers = new ArrayList<>(List.of(done));
        waiting.put(file, callers);
        if (!PlayableFiles.needsAlias(file)) {
            start(file, path, width);
            return;
        }
        Background.run("film-link", "media", "No preview for a film", () -> {
            Path alias = null;
            try {
                alias = PlayableFiles.alias(path, false).orElse(null);
            } finally {
                Path playable = alias;
                Platform.runLater(() -> {
                    if (playable == null) {
                        waiting.remove(file);
                    } else {
                        start(file, playable, width);
                    }
                });
            }
        });
    }

    private void start(String file, Path path, double width) {
        try {
            take(file, path.toUri().toString(), width);
        } catch (RuntimeException e) { // e.g. MediaException for an unsupported file
            Log.debug("media", "No preview for a " + MediaType.extension(file) + " video: " + e.getClass().getSimpleName());
            waiting.remove(file);
        }
    }

    private void take(String file, String uri, double width) {
        MediaPlayer player = new MediaPlayer(new Media(uri));
        player.setMute(true);
        MediaView view = new MediaView(player);
        view.setFitWidth(width);
        view.setPreserveRatio(true);
        view.setSmooth(true);

        PauseTransition giveUp = new PauseTransition(GIVE_UP);
        Runnable finish = () -> {
            giveUp.stop();
            player.dispose();
            waiting.remove(file);
        };
        giveUp.setOnFinished(e -> {
            Log.debug("media", "No preview for a " + MediaType.extension(file) + " video: not ready in time");
            finish.run();
        });
        player.setOnError(() -> {
            Log.debug("media", "No preview for a " + MediaType.extension(file) + " video: " + player.getError().getType());
            finish.run();
        });
        player.setOnReady(() -> {
            Duration length = player.getTotalDuration();
            Duration at = length == null || length.isUnknown() || length.isIndefinite() ? AT
                    : length.divide(2).lessThan(AT) ? length.divide(2) : AT;
            player.seek(at);
            player.play();
            player.pause();
            PauseTransition settle = new PauseTransition(SETTLE);
            settle.setOnFinished(e -> {
                SnapshotParameters parameters = new SnapshotParameters();
                parameters.setFill(Color.BLACK);
                Image frame = view.snapshot(parameters, null);
                List<Consumer<Image>> callers = waiting.get(file);
                finish.run();
                if (frame.getWidth() > 1 && frame.getHeight() > 1) {
                    frames.put(file, frame);
                    if (callers != null) {
                        callers.forEach(c -> c.accept(frame));
                    }
                }
            });
            settle.play();
        });
        giveUp.play();
    }
}
