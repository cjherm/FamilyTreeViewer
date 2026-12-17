package cjherm.familytreeviewer.texts;

import java.io.IOException;

/** A file cannot be used as a language; the message is a text for the user in the current language. */
public final class LanguageFileException extends IOException {

    private static final long serialVersionUID = 1L;

    LanguageFileException(String message) {
        super(message);
    }

    LanguageFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
