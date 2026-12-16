package cjherm.familytreeviewer.ui;

import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;

/** Understandable German error texts instead of Java exceptions in error messages. */
public final class ErrorText {

    private ErrorText() {
    }

    public static String of(Exception e) {
        if (e instanceof NoSuchFileException f) {
            return "Die Datei oder der Ordner wurde nicht gefunden:\n" + f.getFile();
        }
        if (e instanceof AccessDeniedException f) {
            return "Zugriff verweigert. Die Datei ist möglicherweise schreibgeschützt "
                    + "oder in einem anderen Programm geöffnet:\n" + f.getFile();
        }
        if (e instanceof FileAlreadyExistsException f) {
            return "Die Datei existiert bereits:\n" + f.getFile();
        }
        if (e instanceof FileSystemException f) {
            String reason = f.getReason() != null ? f.getReason() : "Unbekannter Fehler";
            return reason + ":\n" + f.getFile();
        }
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : "Unbekannter Fehler (" + e.getClass().getSimpleName() + ")";
    }
}
