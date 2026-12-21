package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.model.MediaItem;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Looks for the files of missing media in a folder and its subfolders (user's wish 2026-12-21): a file is a
 * medium's if it has the medium's size and fingerprint, whatever its name. Media whose size is not known are matched
 * by their file name instead. Folders that cannot be read are skipped.
 */
public final class MediaSearch {

    private MediaSearch() {
    }

    /**
     * @param missing   the media to look for
     * @param cancelled asked between files; the search ends early when it says {@code true}
     * @return the files found, by medium key ({@link MediaItem#file()}); media not found are missing from it
     */
    public static Map<String, Path> search(Path folder, Collection<MediaItem> missing, BooleanSupplier cancelled)
            throws IOException {
        Map<Long, List<MediaItem>> bySize = new HashMap<>();
        Map<String, List<MediaItem>> byName = new HashMap<>();
        for (MediaItem item : missing) {
            if (item.size() != null) {
                bySize.computeIfAbsent(item.size(), s -> new ArrayList<>()).add(item);
            } else {
                byName.computeIfAbsent(fileName(item.file()), s -> new ArrayList<>()).add(item);
            }
        }
        Map<String, Path> found = new LinkedHashMap<>();
        int wanted = missing.size();
        Files.walkFileTree(folder, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                return cancelled.getAsBoolean() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (cancelled.getAsBoolean()) {
                    return FileVisitResult.TERMINATE;
                }
                if (attrs.isRegularFile()) {
                    match(file, attrs.size());
                }
                return found.size() == wanted ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) {
                return FileVisitResult.CONTINUE; // e.g. a folder without access
            }

            private void match(Path file, long size) {
                List<MediaItem> sameSize = bySize.get(size);
                if (sameSize != null && !sameSize.isEmpty()) {
                    try {
                        String fingerprint = MediaFiles.info(file).fingerprint();
                        sameSize.stream()
                                .filter(i -> i.fingerprint() == null || i.fingerprint().equals(fingerprint))
                                .findFirst()
                                .ifPresent(i -> {
                                    found.put(i.file(), file);
                                    sameSize.remove(i);
                                });
                    } catch (IOException e) {
                        // not readable: not this medium's file
                    }
                }
                List<MediaItem> sameName = byName.get(fileName(file.toString()));
                if (sameName != null && !sameName.isEmpty()) {
                    found.put(sameName.remove(0).file(), file);
                }
            }
        });
        return found;
    }

    /** The file name of a key or path, in lower case (Windows ignores case). */
    private static String fileName(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return path.substring(slash + 1).toLowerCase(Locale.ROOT);
    }
}
