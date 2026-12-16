package cjherm.familytreeviewer.problem;

/**
 * A problem with a file or resource that the user is told about. The lower layers (GEDCOM, model,
 * chronicle) only name the problem and its arguments; the UI turns it into a text in the current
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
    UNSUPPORTED_MEDIA
}
