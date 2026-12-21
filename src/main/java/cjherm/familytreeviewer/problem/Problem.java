package cjherm.familytreeviewer.problem;

/**
 * A problem with a file or resource that the user is told about. The lower layers (GEDCOM, model,
 * chronicle, network, updates, map, Windows) only name the problem and its arguments; the UI turns it into a text in the current
 * language (see {@code ErrorText}), so these layers never need the texts.
 */
public enum Problem {
    /** Args: line number, line. */
    GEDCOM_INVALID_LINE,
    /** Args: line number, line. */
    GEDCOM_LINE_WITHOUT_RECORD,
    GEDCOM_NO_HEADER,
    /** Args: resource path. */
    NAME_DAYS_LIST_MISSING,
    /** Args: file name. */
    AUTOSAVE_ALREADY_OPEN,
    /** Args: working directory. */
    AUTOSAVE_LOCK_FAILED,
    AUTOSAVE_RECOVERY_OPEN,
    /** Args: name of the ZIP entry. */
    CHRONICLE_INVALID_ENTRY,
    CHRONICLE_NO_TREE,
    /** Args: message of the XML parser. */
    CHRONICLE_INVALID_XML,
    CHRONICLE_NO_ROOT,
    CHRONICLE_NO_VERSION,
    CHRONICLE_LINE_WITHOUT_TAG,
    /** Args: version number found in the file. */
    CHRONICLE_NEWER_VERSION,
    /** Args: message of the XML writer. */
    CHRONICLE_WRITE_FAILED,
    /** Args: file name. */
    UNSUPPORTED_IMAGE,
    /** Args: file name. */
    UNSUPPORTED_MEDIA,
    /** A file left where it is was added a second time. Args: file name. */
    MEDIA_ALREADY_ADDED,
    /** Saving: the media folder holds another file of the same name. Args: path below the chronicle folder. */
    MEDIA_NAME_TAKEN,
    /** The file to import into a chronicle contains no persons. */
    IMPORT_NO_PERSONS,
    /** Waiting or a connection was interrupted. */
    INTERRUPTED,
    /** An online function was used although it is switched off in the settings. */
    ONLINE_NOT_ALLOWED,
    /** Args: HTTP status, server host name (never the full address: it may contain a place name). */
    MAP_HTTP_ERROR,
    /** No release has been published yet. */
    UPDATE_NO_RELEASE,
    /** Args: HTTP status. */
    UPDATE_HTTP_ERROR,
    UPDATE_BAD_ANSWER,
    /** Args: version. */
    UPDATE_NO_DOWNLOAD,
    UPDATE_CHECKSUM_MISMATCH,
    UPDATE_BAD_ARCHIVE,
    /** Updates are only possible in the built program. */
    UPDATES_UNAVAILABLE,
    /** Registering the file type is only possible in the built program. */
    FILE_ASSOCIATION_ONLY_EXE,
    /** Args: exit code of {@code reg.exe}. */
    FILE_ASSOCIATION_REJECTED,
    /** Args: the command that took too long. */
    FILE_ASSOCIATION_TIMEOUT
}
