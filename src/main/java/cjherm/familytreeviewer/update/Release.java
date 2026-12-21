package cjherm.familytreeviewer.update;

import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A published version on GitHub: the program as ZIP ({@code FamilyTreeViewer-<version>.zip})
 * and its SHA-256 checksum ({@code …zip.sha256}).
 *
 * @param version   without the leading {@code v} of the tag, e.g. {@code 1.2.0}
 * @param published when it was published, or {@code null}
 * @param notes     the release notes (list of changes), may be empty
 * @param size      size of the ZIP in bytes, 0 if unknown
 */
public record Release(String version, Instant published, String notes, URI zip, URI checksum, long size) {

    /**
     * Reads the answer of {@code GET /repos/{owner}/{repo}/releases/latest}.
     *
     * @param requireHttps download addresses must use HTTPS (off only for a local test server)
     */
    static Release fromJson(String json, boolean requireHttps) throws IOException {
        Map<?, ?> release;
        try {
            if (!(Json.parse(json) instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("object expected");
            }
            release = map;
        } catch (IllegalArgumentException e) {
            throw new ProblemException(Problem.UPDATE_BAD_ANSWER, e);
        }
        String tag = text(release.get("tag_name"));
        if (tag.isEmpty()) {
            throw new ProblemException(Problem.UPDATE_BAD_ANSWER);
        }
        String version = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
        Instant published = null;
        try {
            String date = text(release.get("published_at"));
            published = date.isEmpty() ? null : Instant.parse(date);
        } catch (RuntimeException e) {
            // unknown date
        }
        URI zip = null;
        URI checksum = null;
        long size = 0;
        String zipName = null;
        List<?> assets = release.get("assets") instanceof List<?> list ? list : List.of();
        for (Object asset : assets) {
            if (asset instanceof Map<?, ?> a && text(a.get("name")).toLowerCase().endsWith(".zip")) {
                zipName = text(a.get("name"));
                zip = uri(a.get("browser_download_url"), requireHttps);
                size = a.get("size") instanceof Double d ? d.longValue() : 0;
                break;
            }
        }
        for (Object asset : assets) {
            if (zipName != null && asset instanceof Map<?, ?> a && text(a.get("name")).equalsIgnoreCase(zipName + ".sha256")) {
                checksum = uri(a.get("browser_download_url"), requireHttps);
            }
        }
        if (zip == null || checksum == null) {
            throw new ProblemException(Problem.UPDATE_NO_DOWNLOAD, version);
        }
        return new Release(version, published, notes(text(release.get("body"))), zip, checksum, size);
    }

    /**
     * Marks the end of the changes in a release's text: below it the release page explains the download, which the
     * update dialog leaves out (written by {@code .github/workflows/release.yml}).
     */
    static final String DOWNLOAD_MARKER = "<!-- download -->";

    /** The changes of a release text, without the download explanation below {@link #DOWNLOAD_MARKER}. */
    static String notes(String body) {
        int marker = body.indexOf(DOWNLOAD_MARKER);
        return (marker < 0 ? body : body.substring(0, marker)).strip();
    }

    private static String text(Object value) {
        return value instanceof String s ? s : "";
    }

    private static URI uri(Object value, boolean requireHttps) throws IOException {
        try {
            URI uri = URI.create(text(value));
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            if (!scheme.equals("https") && (requireHttps || !scheme.equals("http"))) {
                throw new IllegalArgumentException("not https: " + uri);
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new ProblemException(Problem.UPDATE_BAD_ANSWER, e);
        }
    }
}
