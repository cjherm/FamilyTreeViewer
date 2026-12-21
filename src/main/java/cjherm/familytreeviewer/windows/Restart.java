package cjherm.familytreeviewer.windows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Restarts the program, e.g. after the language was changed: the user interface asks for it with
 * {@link #request}, closes everything and exits; at the very end of the program ({@code Application.stop}, after the
 * log was closed) {@link #launchIfRequested} starts the .exe again. Starting it only then means the new start finds
 * a finished log of this one and does not report it as crashed.
 * <p>
 * Only possible in the built .exe (see {@link #isAvailable}); when started from Gradle or the IDE there is no
 * program to start again.
 */
public final class Restart {

    /** Whether a restart was requested, and the file to open again ({@code null}: none). */
    private static volatile boolean requested;
    private static volatile Path reopen;

    private Restart() {
    }

    /** {@code true} if the program can start itself again (it runs as the built .exe). */
    public static boolean isAvailable() {
        Path exe = FileAssociation.executable();
        return exe != null && Files.isRegularFile(exe);
    }

    /**
     * Starts the program again once this one has ended; the caller then exits.
     *
     * @param file the file to open again after the restart, or {@code null}
     */
    public static void request(Path file) {
        reopen = file;
        requested = true;
    }

    /** At the program's end: starts the .exe again if {@link #request} was called. Never throws. */
    public static void launchIfRequested() {
        Path exe = FileAssociation.executable();
        if (!requested || exe == null) {
            return;
        }
        try {
            new ProcessBuilder(command(exe, reopen)).directory(exe.getParent().toFile()).start();
        } catch (IOException | RuntimeException e) {
            // the log is already closed: the user starts the program by hand
        }
    }

    /** The command line of the restart: the .exe and, if any, the file to open. */
    static List<String> command(Path exe, Path file) {
        List<String> command = new ArrayList<>(List.of(exe.toString()));
        if (file != null) {
            command.add(file.toString());
        }
        return command;
    }
}
