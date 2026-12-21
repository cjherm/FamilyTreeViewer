package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import cjherm.familytreeviewer.texts.LanguageFileException;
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
        if (e instanceof ProblemException p) {
            return of(p.problem(), p.args());
        }
        if (e instanceof GedcomParseException p) {
            return of(p.problem(), p.args());
        }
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
        if (e instanceof LanguageFileException) {
            return e.getMessage(); // already a text for the user
        }
        // never a technical message (often English): the details are in the log
        return Texts.get("error.unexpected");
    }

    /**
     * Whether the program has no understandable text for the error; the message then points to the log file
     * (see {@link Dialogs#error}).
     */
    public static boolean isUnexpected(Exception e) {
        return !(e instanceof ProblemException || e instanceof GedcomParseException
                || e instanceof FileSystemException || e instanceof LanguageFileException);
    }

    /** The text for a problem reported by the lower layers (GEDCOM, model, chronicle, network, updates). */
    public static String of(Problem problem, Object... args) {
        return switch (problem) {
            case GEDCOM_INVALID_LINE -> Texts.get("gedcom.invalidLine", args);
            case GEDCOM_LINE_WITHOUT_RECORD -> Texts.get("gedcom.lineWithoutRecord", args);
            case GEDCOM_NO_HEADER -> Texts.get("gedcom.noHeader");
            case NAME_DAYS_LIST_MISSING -> Texts.get("nameDays.listMissing", args);
            case AUTOSAVE_ALREADY_OPEN -> Texts.get("autosave.alreadyOpen", args);
            case AUTOSAVE_LOCK_FAILED -> Texts.get("autosave.lockFailed", args);
            case AUTOSAVE_RECOVERY_OPEN -> Texts.get("autosave.recoveryOpen");
            case CHRONICLE_INVALID_ENTRY -> Texts.get("chronik.invalidEntry", args);
            case CHRONICLE_NO_TREE -> Texts.get("document.noTree");
            case CHRONICLE_INVALID_XML -> Texts.get("chronik.invalidXml", args);
            case CHRONICLE_NO_ROOT -> Texts.get("chronik.invalidXml", Texts.get("chronik.noRoot"));
            case CHRONICLE_NO_VERSION -> Texts.get("chronik.invalidXml", Texts.get("chronik.noVersion"));
            case CHRONICLE_LINE_WITHOUT_TAG -> Texts.get("chronik.invalidXml", Texts.get("chronik.lineWithoutTag"));
            case CHRONICLE_NEWER_VERSION -> Texts.get("chronik.newerVersion", args);
            case CHRONICLE_WRITE_FAILED -> Texts.get("chronik.writeFailed", args);
            case UNSUPPORTED_IMAGE -> Texts.get("document.unsupportedImage", args);
            case UNSUPPORTED_MEDIA -> Texts.get("document.unsupportedMedia", args);
            case MEDIA_ALREADY_ADDED -> Texts.get("document.mediaAlreadyAdded", args);
            case MEDIA_NAME_TAKEN -> Texts.get("document.mediaNameTaken", args);
            case IMPORT_NO_PERSONS -> Texts.get("importChronicle.noPersons");
            case INTERRUPTED -> Texts.get("common.interrupted");
            case ONLINE_NOT_ALLOWED -> Texts.get("online.notAllowed");
            case MAP_HTTP_ERROR -> Texts.get("map.httpError", args);
            case UPDATE_NO_RELEASE -> Texts.get("update.noRelease");
            case UPDATE_HTTP_ERROR -> Texts.get("update.httpError", args);
            case UPDATE_BAD_ANSWER -> Texts.get("update.badAnswer");
            case UPDATE_NO_DOWNLOAD -> Texts.get("update.noDownload", args);
            case UPDATE_CHECKSUM_MISMATCH -> Texts.get("update.checksumMismatch");
            case UPDATE_BAD_ARCHIVE -> Texts.get("update.badArchive");
            case UPDATES_UNAVAILABLE -> Texts.get("settings.updatesUnavailable");
            case FILE_ASSOCIATION_ONLY_EXE -> Texts.get("fileAssociation.onlyExe");
            case FILE_ASSOCIATION_REJECTED -> Texts.get("fileAssociation.rejected", args);
            case FILE_ASSOCIATION_TIMEOUT -> Texts.get("fileAssociation.timeout", args);
        };
    }
}
