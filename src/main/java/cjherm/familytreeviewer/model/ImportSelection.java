package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The part of another chronicle that belongs to the persons chosen for an import. Nothing in the result points to a
 * record that is left out.
 * <ul>
 *   <li>A family comes along with two chosen members, or with one chosen partner if it has data of its own (e.g. the
 *       marriage); the members not chosen are missing in it.</li>
 *   <li>Notes, sources and other shared records come along if something chosen points to them.</li>
 *   <li>A medium comes along if a chosen person is tagged on it or has the portrait from it; tags and portraits of the
 *       other persons are left out.</li>
 * </ul>
 *
 * @param records  the records to import
 * @param data     the media and portraits to import
 * @param persons  number of persons
 * @param families number of families
 * @param lostLinks pairs of a chosen person and a partner, parent or child that is not chosen
 */
public record ImportSelection(List<GedcomNode> records, ChronicleData data, int persons, int families, int lostLinks) {

    private static final Set<String> PARTNER_TAGS = Set.of("HUSB", "WIFE");
    /** What does not count as a family's own data: its members and what programs note about the record. */
    private static final Set<String> NO_OWN_DATA = Set.of("HUSB", "WIFE", "CHIL", "NCHI", "CHAN", "RIN", "REFN", "_UID");

    /**
     * @param records the other chronicle's records (left unchanged)
     * @param data    its media and portraits (left unchanged)
     * @param chosen  identifiers of the chosen persons, or {@code null} for everything
     */
    public static ImportSelection of(List<GedcomNode> records, ChronicleData data, Set<String> chosen) {
        if (chosen == null) {
            return new ImportSelection(records, data, count(records, "INDI"), count(records, "FAM"), 0);
        }
        Map<String, GedcomNode> byId = new HashMap<>();
        records.stream().filter(r -> r.getXref() != null).forEach(r -> byId.putIfAbsent(r.getXref(), r));

        Set<GedcomNode> kept = new HashSet<>();
        Set<Set<String>> lost = new HashSet<>();
        for (GedcomNode record : records) {
            if (record.getTag().equals("INDI") && record.getXref() != null && chosen.contains(record.getXref())) {
                kept.add(record);
            } else if (record.getTag().equals("FAM")) {
                if (belongs(record, chosen)) {
                    kept.add(record);
                }
                collectLost(record, chosen, byId, lost);
            }
        }
        keepReferenced(kept, byId);

        List<GedcomNode> result = new ArrayList<>();
        for (GedcomNode record : records) {
            if (kept.contains(record)) {
                result.add(withoutDangling(record, byId, kept));
            }
        }
        return new ImportSelection(result, mediaOf(data, chosen), count(result, "INDI"), count(result, "FAM"),
                lost.size());
    }

    /** Number of media files. */
    public int media() {
        return data.getMediaItems().size();
    }

    private static int count(List<GedcomNode> records, String tag) {
        return (int) records.stream().filter(r -> r.getTag().equals(tag)).count();
    }

    private static boolean belongs(GedcomNode family, Set<String> chosen) {
        List<String> partners = partners(family).stream().filter(chosen::contains).toList();
        Set<String> members = new HashSet<>(partners);
        children(family).stream().filter(chosen::contains).forEach(members::add);
        return members.size() >= 2 || !partners.isEmpty()
                && family.getChildren().stream().anyMatch(c -> !NO_OWN_DATA.contains(c.getTag()));
    }

    /** Adds the pairs partner–partner and parent–child of which only one person is chosen. */
    private static void collectLost(GedcomNode family, Set<String> chosen, Map<String, GedcomNode> byId,
                                    Set<Set<String>> lost) {
        List<String> partners = partners(family).stream().filter(byId::containsKey).toList();
        Collection<String> others = new LinkedHashSet<>(partners);
        children(family).stream().filter(byId::containsKey).forEach(others::add);
        for (String partner : partners) {
            for (String other : others) {
                if (chosen.contains(partner) != chosen.contains(other)) {
                    lost.add(Set.of(partner, other));
                }
            }
        }
    }

    private static List<String> partners(GedcomNode family) {
        return family.getChildren().stream().filter(c -> PARTNER_TAGS.contains(c.getTag()))
                .map(ImportSelection::pointer).filter(Objects::nonNull).toList();
    }

    private static List<String> children(GedcomNode family) {
        return family.children("CHIL").stream().map(ImportSelection::pointer).filter(Objects::nonNull).toList();
    }

    /** Adds the notes, sources etc. that the kept records point to, also through each other. */
    private static void keepReferenced(Set<GedcomNode> kept, Map<String, GedcomNode> byId) {
        Deque<GedcomNode> open = new ArrayDeque<>(kept);
        while (!open.isEmpty()) {
            GedcomNode node = open.remove();
            GedcomNode target = pointer(node) == null ? null : byId.get(pointer(node));
            if (target != null && !target.getTag().equals("INDI") && !target.getTag().equals("FAM")
                    && kept.add(target)) {
                open.add(target);
            }
            open.addAll(node.getChildren());
        }
    }

    /** A copy without the lines that point to a record left out (with everything below them). */
    private static GedcomNode withoutDangling(GedcomNode node, Map<String, GedcomNode> byId, Set<GedcomNode> kept) {
        GedcomNode copy = new GedcomNode(node.getLevel(), node.getXref(), node.getTag(), node.getValue());
        for (GedcomNode child : node.getChildren()) {
            GedcomNode target = pointer(child) == null ? null : byId.get(pointer(child));
            if (target == null || kept.contains(target)) {
                copy.addChild(withoutDangling(child, byId, kept));
            }
        }
        return copy;
    }

    /** The value if it looks like an identifier ({@code @I3@}), otherwise {@code null}. */
    private static String pointer(GedcomNode node) {
        String value = node.getValue() == null ? "" : node.getValue().trim();
        return value.length() > 2 && value.startsWith("@") && value.endsWith("@") ? value : null;
    }

    private static ChronicleData mediaOf(ChronicleData data, Set<String> chosen) {
        ChronicleData result = new ChronicleData();
        List<Portrait> portraits = data.getPortraits().stream().filter(p -> chosen.contains(p.personId())).toList();
        for (MediaItem item : data.getMediaItems()) {
            List<MediaTag> tags = item.tags().stream().filter(t -> chosen.contains(t.personId())).toList();
            if (!tags.isEmpty() || portraits.stream().anyMatch(p -> p.file().equals(item.file()))) {
                result.addMediaItem(new MediaItem(item.file(), item.title(), tags, item.size(), item.fingerprint()));
            }
        }
        portraits.forEach(result::setPortrait);
        return result;
    }
}
