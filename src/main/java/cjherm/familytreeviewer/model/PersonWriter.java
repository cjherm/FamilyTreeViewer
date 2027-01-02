package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

import java.util.List;
import java.util.Objects;

/**
 * Writes the data from {@link PersonData} into a person's GEDCOM record.
 * Data the application does not know is kept unchanged.
 */
final class PersonWriter {

    private PersonWriter() {
    }

    /** Transfers all data; the person must be reloaded afterwards. */
    static void write(Person person, PersonData data) {
        GedcomNode node = person.getNode();

        String given = trim(data.givenName());
        String surname = trim(data.surname());
        GedcomNode name = node.child("NAME").orElseGet(() -> node.insertChild(0, "NAME", ""));
        name.setValue(surname.isEmpty() ? given : (given + " /" + surname + "/").trim());
        name.setChildValue("GIVN", given);
        name.setChildValue("SURN", surname);
        // Only write on a change, so birth names stored differently are kept
        String birthSurname = trim(data.birthSurname());
        if (birthSurname.equals(surname)) {
            birthSurname = "";
        }
        if (!birthSurname.equals(trim(person.getBirthSurname()))
                || (!birthSurname.isEmpty() && !given.equals(person.getGivenName()))) {
            writeBirthName(node, name, given, birthSurname);
        }

        node.setChildValue("SEX", data.sex().toGedcom());
        writeEvent(node, "BIRT", data.birthDate(), data.birthPlace(), false);
        GedcomNode baptism = Person.baptismNode(node);
        writeEvent(node, baptism != null ? baptism.getTag() : Person.BAPTISM_TAG, data.baptism());
        writeEvent(node, Person.FIRST_COMMUNION_TAG, data.firstCommunion());
        writeEvent(node, Person.CONFIRMATION_TAG, data.confirmation());
        if (data.deceased()) {
            writeEvent(node, "DEAT", data.deathDate(), data.deathPlace(), true);
        } else {
            node.child("DEAT").ifPresent(node::removeChild);
        }
        if (data.occupations() != null) {
            writeActivities(node, Activity.OCCUPATION_TAG, data.occupations());
        } else {
            node.setChildValue(Activity.OCCUPATION_TAG, data.occupation());
        }
        writeNotes(person, data.notes());

        if (data.noChildren()) {
            node.setChildValue("NCHI", "0");
        } else {
            node.child("NCHI").filter(n -> n.getValue().trim().equals("0")).ifPresent(node::removeChild);
        }
        // Only write on a change: an unreadable value (e.g. from another program)
        // is kept otherwise.
        if (!Objects.equals(data.nameDay(), person.getNameDay())) {
            if (data.nameDay() != null) {
                node.setChildValue(Person.NAME_DAY_TAG, GedcomDate.formatDayMonth(data.nameDay()));
            } else {
                node.child(Person.NAME_DAY_TAG).ifPresent(node::removeChild);
            }
        }
        if (data.noSiblings()) {
            node.setChildValue(Person.NO_SIBLINGS_TAG, "Y");
        } else {
            node.child(Person.NO_SIBLINGS_TAG).ifPresent(node::removeChild);
        }

        if (data.lifeText() != null) {
            if (data.lifeText().isBlank()) {
                node.child(Person.LIFE_TEXT_TAG).ifPresent(node::removeChild);
            } else {
                node.setChildValue(Person.LIFE_TEXT_TAG, data.lifeText().trim());
            }
        }

        if (data.education() != null) {
            writeActivities(node, Activity.EDUCATION_TAG, data.education());
        }

        for (PersonData.Partnership partnership : data.partnerships()) {
            person.getSpouseFamilies().stream()
                    .filter(f -> f.getId().equals(partnership.familyId()))
                    .findFirst()
                    .ifPresent(family -> writePartnership(family.getNode(), partnership));
        }
    }

    /**
     * Writes education stages or occupations in order into the existing lines with the tag
     * (other sub-lines such as sources are kept); surplus lines are deleted, additional ones
     * appended. Empty entries are left out.
     */
    private static void writeActivities(GedcomNode node, String tag, List<Activity> entries) {
        List<Activity> wanted = entries.stream().filter(e -> !e.isEmpty()).toList();
        List<GedcomNode> existing = node.children(tag);
        for (int i = 0; i < Math.max(wanted.size(), existing.size()); i++) {
            if (i >= wanted.size()) {
                node.removeChild(existing.get(i));
                continue;
            }
            Activity entry = wanted.get(i);
            GedcomNode line = i < existing.size() ? existing.get(i) : node.addChild(tag, "");
            line.setValue(trim(entry.name()));
            line.setChildValue("AGNC", entry.agency());
            line.setChildValue("DATE", entry.date());
            line.setChildValue("PLAC", entry.place());
        }
    }

    /** Engagement, marriage and divorce into the family record. */
    static void writePartnership(GedcomNode family, PersonData.Partnership partnership) {
        writeEvent(family, Family.ENGAGEMENT_TAG, partnership.engagement());
        writeEvent(family, Family.MARRIAGE_TAG, partnership.marriage());
        if (partnership.divorced()) {
            Event divorce = partnership.divorce();
            writeEvent(family, Family.DIVORCE_TAG, divorce == null ? null : divorce.date(),
                    divorce == null ? null : divorce.place(), true);
        } else {
            family.child(Family.DIVORCE_TAG).ifPresent(family::removeChild);
        }
    }

    /**
     * Birth name as a further {@code NAME} with {@code TYPE birth} right after the main name
     * (GEDCOM 5.5.1); empty removes it.
     */
    static void writeBirthName(GedcomNode node, GedcomNode mainName, String given, String birthSurname) {
        GedcomNode birthName = Person.birthNameNode(node);
        if (birthSurname.isEmpty()) {
            if (birthName != null) {
                node.removeChild(birthName);
            }
            return;
        }
        if (birthName == null) {
            birthName = node.insertChild(node.getChildren().indexOf(mainName) + 1, "NAME", "");
            birthName.setChildValue("TYPE", "birth");
        }
        birthName.setValue((given + " /" + birthSurname + "/").trim());
        birthName.setChildValue("GIVN", given);
        birthName.setChildValue("SURN", birthSurname);
    }

    private static void writeEvent(GedcomNode node, String tag, Event event) {
        writeEvent(node, tag, event == null ? null : event.date(), event == null ? null : event.place(), false);
    }

    /**
     * @param keepIfEmpty keep the event even without date and place (GEDCOM: {@code 1 DEAT Y})
     */
    private static void writeEvent(GedcomNode node, String tag, String date, String place, boolean keepIfEmpty) {
        boolean empty = isBlank(date) && isBlank(place);
        GedcomNode event = node.child(tag).orElse(null);
        if (event == null) {
            if (empty && !keepIfEmpty) {
                return;
            }
            event = node.addChild(tag, "");
        }
        event.setChildValue("DATE", date);
        // New place: the old place's coordinates no longer apply; without a place the line is removed entirely
        GedcomNode plac = event.child("PLAC").orElse(null);
        if (plac != null && !plac.getValue().trim().equals(isBlank(place) ? "" : place.trim())) {
            plac.child("MAP").ifPresent(plac::removeChild);
            if (isBlank(place)) {
                event.removeChild(plac);
            }
        }
        event.setChildValue("PLAC", place);
        if (event.getChildren().isEmpty()) {
            if (keepIfEmpty) {
                event.setValue("Y");
            } else {
                node.removeChild(event);
            }
        } else {
            event.setValue("");
        }
    }

    /**
     * Replaces notes in order; empty ones are deleted, additional ones appended.
     * References to note records are kept (their text is changed).
     */
    private static void writeNotes(Person person, List<String> texts) {
        GedcomNode node = person.getNode();
        List<Note> existing = person.getNoteEntries();
        for (int i = 0; i < Math.max(existing.size(), texts.size()); i++) {
            String text = i < texts.size() ? trim(texts.get(i)) : "";
            if (i < existing.size()) {
                Note note = existing.get(i);
                if (text.isEmpty()) {
                    node.removeChild(note.reference());
                } else {
                    note.text().setValue(text);
                }
            } else if (!text.isEmpty()) {
                node.addChild("NOTE", text);
            }
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
