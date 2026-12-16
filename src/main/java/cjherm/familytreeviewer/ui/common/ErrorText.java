package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.texts.Texts;

import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;

/** Understandable error texts instead of Java exceptions in error messages. */
public final class ErrorText {

    private ErrorText() {
    }

    public static String of(Exception e) {
        if (e instanceof NoSuchFileException f) {
            return Texts.get("error.notFound", f.getFile());
        }
        if (e instanceof AccessDeniedException f) {
            return Texts.get("error.accessDenied", f.getFile());
        }
        if (e instanceof FileAlreadyExistsException f) {
            return Texts.get("error.exists", f.getFile());
        }
        if (e instanceof FileSystemException f) {
            String reason = f.getReason() != null ? f.getReason() : Texts.get("error.unknown");
            return Texts.get("error.fileSystem", reason, f.getFile());
        }
        String message = e.getMessage();
        return message != null && !message.isBlank() ? message : Texts.get("error.unknownType", e.getClass().getSimpleName());
    }
}
