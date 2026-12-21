package cjherm.familytreeviewer.model;

/**
 * What happens to a media file added to a chronicle (Chronicle Preferences, user's decision 2026-12-21). Stored by
 * {@link #name()} in the chronicle: never rename a constant.
 */
public enum MediaStorage {
    /** Copied into the chronicle's folder {@code Media\Photos}, {@code Media\Videos} or {@code Media\Audio}; the default. */
    COPY,
    /** Left where it is; the chronicle only stores its path. */
    LINK
}
