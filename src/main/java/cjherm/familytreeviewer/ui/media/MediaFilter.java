package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;

import java.util.ArrayList;
import java.util.List;

/**
 * The search on the media page: every typed word must occur somewhere in the title, file name, date, place,
 * description or the names of the persons (also the birth name). Upper case and accents do not matter.
 */
final class MediaFilter {

    private final FamilyTree tree;
    private final List<String> words;

    MediaFilter(FamilyTree tree, String query) {
        this.tree = tree;
        String normal = query == null ? "" : NameDays.normalize(query).strip();
        this.words = normal.isEmpty() ? List.of() : List.of(normal.split("\\s+"));
    }

    boolean isEmpty() {
        return words.isEmpty();
    }

    boolean matches(MediaItem item) {
        if (words.isEmpty()) {
            return true;
        }
        String text = text(item);
        return words.stream().allMatch(text::contains);
    }

    private String text(MediaItem item) {
        List<String> parts = new ArrayList<>();
        parts.add(MediaTiles.title(item));
        parts.add(item.file().substring(Math.max(item.file().lastIndexOf('/'), item.file().lastIndexOf('\\')) + 1));
        if (item.details().date() != null) {
            parts.add(GedcomDateFormatter.format(item.details().date()));
        }
        parts.add(item.details().place());
        parts.add(item.details().note());
        for (MediaTag tag : item.tags()) {
            Person person = tree.getPerson(tag.personId());
            if (person != null) {
                parts.add(PersonFormat.fullName(person));
                parts.add(person.getBirthSurname());
            }
        }
        parts.removeIf(part -> part == null);
        return NameDays.normalize(String.join("\n", parts));
    }
}
