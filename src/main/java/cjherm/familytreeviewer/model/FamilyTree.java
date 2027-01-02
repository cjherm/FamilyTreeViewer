package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.gedcom.GedcomParser;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Persons and families of a GEDCOM file, linked to each other. Every change is one undo step; persons and families
 * can be added ({@link #addPerson}) and persons deleted ({@link #deletePerson}).
 */
public final class FamilyTree {

    private final List<GedcomNode> records;
    private final Map<String, Person> persons = new LinkedHashMap<>();
    private final Map<String, Family> families = new LinkedHashMap<>();
    private final Map<String, GedcomNode> noteRecords = new HashMap<>();
    /**
     * Every person and family ever built from a record, so undo/redo of adding or deleting gives back the same
     * objects (the UI keeps references to persons).
     */
    private final Map<GedcomNode, Person> knownPersons = new IdentityHashMap<>();
    private final Map<GedcomNode, Family> knownFamilies = new IdentityHashMap<>();
    private final EditHistory history = new EditHistory();
    /** Additional data of the chronicle (images); part of the undo history. */
    private final ChronicleData chronicleData = new ChronicleData();
    /** State (see {@link EditHistory#currentState()}) of the last saved version. */
    private long savedState = 0;

    private FamilyTree(List<GedcomNode> records) {
        this.records = new ArrayList<>(records);
        build();
    }

    public static FamilyTree load(Path file) throws IOException, GedcomParseException {
        return new FamilyTree(new GedcomParser().parse(file));
    }

    public static FamilyTree of(List<GedcomNode> records) {
        return new FamilyTree(records);
    }

    /** Builds persons and families from the records (again, after records were added or removed). */
    private void build() {
        noteRecords.clear();
        for (GedcomNode record : records) {
            if (record.getTag().equals("NOTE") && record.getXref() != null) {
                noteRecords.put(record.getXref(), record);
            }
        }

        persons.clear();
        for (GedcomNode record : records) {
            if (record.getTag().equals("INDI") && record.getXref() != null) {
                persons.put(record.getXref(), knownPersons.computeIfAbsent(record,
                        r -> new Person(r, resolveNotes(r))));
            }
        }

        families.clear();
        for (GedcomNode record : records) {
            if (record.getTag().equals("FAM") && record.getXref() != null) {
                families.put(record.getXref(), knownFamilies.computeIfAbsent(record, Family::new));
            }
        }
        relink();
    }

    /** Rebuilds all links between persons and families from the GEDCOM data. */
    private void relink() {
        persons.values().forEach(Person::clearFamilies);
        families.values().forEach(Family::clearMembers);
        for (Family family : families.values()) {
            GedcomNode record = family.getNode();
            Person husband = persons.get(record.childValue("HUSB"));
            if (husband != null) {
                family.setHusband(husband);
                husband.addSpouseFamily(family);
            }
            Person wife = persons.get(record.childValue("WIFE"));
            if (wife != null) {
                family.setWife(wife);
                wife.addSpouseFamily(family);
            }
            for (GedcomNode chil : record.children("CHIL")) {
                Person child = persons.get(chil.getValue());
                if (child != null) {
                    family.addChild(child);
                    child.addParentFamily(family);
                }
            }
        }
    }

    private List<Note> resolveNotes(GedcomNode record) {
        List<Note> notes = new ArrayList<>();
        for (GedcomNode note : record.children("NOTE")) {
            GedcomNode referenced = noteRecords.get(note.getValue());
            GedcomNode text = referenced != null ? referenced : note;
            if (!text.getValue().isBlank()) {
                notes.add(new Note(note, text));
            }
        }
        return notes;
    }

    // --- Editing --------------------------------------------------------

    /** {@code true} if something was changed since loading or the last save. */
    public boolean isModified() {
        return history.currentState() != savedState;
    }

    /** Marks the current state as saved. */
    public void markSaved() {
        savedState = history.currentState();
    }

    /** Marks the current state as unsaved (e.g. after a recovery). */
    public void markUnsaved() {
        savedState = Long.MIN_VALUE;
    }

    // --- Undo / redo -----------------------------------------

    public boolean canUndo() {
        return history.canUndo();
    }

    public int getMaxUndoSteps() {
        return history.getMaxSteps();
    }

    /** Changes the maximum number of undo steps; the oldest surplus steps are discarded. */
    public void setMaxUndoSteps(int maxSteps) {
        history.setMaxSteps(maxSteps);
    }

    public boolean canRedo() {
        return history.canRedo();
    }

    /** Description of the change {@link #undo()} would revert, or {@code null}. */
    public EditDescription getUndoDescription() {
        return history.undoDescription();
    }

    /** Description of the change {@link #redo()} would repeat, or {@code null}. */
    public EditDescription getRedoDescription() {
        return history.redoDescription();
    }

    /** Reverts the last change. @return the person to show (e.g. the edited one), or {@code null} */
    public Person undo() {
        EditHistory.Change change = history.undo();
        if (change.dataBefore() != null) {
            chronicleData.restoreFrom(change.dataBefore());
        }
        if (change.records() != null) {
            restoreRecords(change.records().before());
        } else {
            reload(change.affected());
        }
        return change.undoPerson();
    }

    /** Repeats the change reverted last. @return the edited person, or {@code null} */
    public Person redo() {
        EditHistory.Change change = history.redo();
        if (change.dataAfter() != null) {
            chronicleData.restoreFrom(change.dataAfter());
        }
        if (change.records() != null) {
            restoreRecords(change.records().after());
        } else {
            reload(change.affected());
        }
        return change.person();
    }

    /** Puts back a list of records and rebuilds everything from it. */
    private void restoreRecords(List<GedcomNode> list) {
        records.clear();
        records.addAll(list);
        build();
        persons.values().forEach(p -> p.load(resolveNotes(p.getNode())));
    }

    // --- Images -------------------------------------------------------------

    /** Additional data of the chronicle (images with tags). Only change it via {@link #editMedia}. */
    public ChronicleData getChronicleData() {
        return chronicleData;
    }

    /**
     * Changes images or tags as one undo step.
     *
     * @param description what the step does, for the undo/redo tooltips
     * @return {@code false} if nothing changed
     */
    public boolean editMedia(EditDescription.Media description, Consumer<ChronicleData> edit) {
        Edit step = new Edit();
        step.touchData();
        edit.accept(chronicleData);
        if (step.dataUnchanged()) {
            return false;
        }
        step.record(description, null, List.of());
        return true;
    }

    /** The media, tags and portraits at one moment, to come back to ({@link #revertMedia}). */
    public static final class MediaCheckpoint {
        private final long state;
        private final ChronicleData data;

        private MediaCheckpoint(long state, ChronicleData data) {
            this.state = state;
            this.data = data;
        }
    }

    public MediaCheckpoint mediaCheckpoint() {
        return new MediaCheckpoint(history.currentState(), chronicleData.copy());
    }

    /** Whether anything was changed since the checkpoint. */
    public boolean isChangedSince(MediaCheckpoint checkpoint) {
        return history.currentState() != checkpoint.state;
    }

    /**
     * Takes back all steps since the checkpoint; they can be redone. Only if nothing but media was changed since
     * then ({@link #editMedia}).
     *
     * @return {@code false} if nothing was changed
     */
    public boolean revertMedia(MediaCheckpoint checkpoint) {
        if (!isChangedSince(checkpoint)) {
            return false;
        }
        history.undoTo(checkpoint.state);
        chronicleData.restoreFrom(checkpoint.data);
        return true;
    }

    private void reload(List<Person> affected) {
        affected.forEach(p -> p.load(resolveNotes(p.getNode())));
        relink();
    }

    /** Nodes an edit of the person can change: the person and linked notes. */
    private List<GedcomNode> nodesOf(Person person) {
        List<GedcomNode> nodes = new ArrayList<>();
        nodes.add(person.getNode());
        for (GedcomNode note : person.getNode().children("NOTE")) {
            GedcomNode record = noteRecords.get(note.getValue());
            if (record != null && !nodes.contains(record)) {
                nodes.add(record);
            }
        }
        return nodes;
    }

    // --- Conflicts ------------------------------------------------------------

    /**
     * Conflicts that {@code data} would newly create: "no children/siblings" is newly set
     * although such entries exist. Flags that were already set before are not reported again.
     */
    public List<Conflict> findNewConflicts(Person person, PersonData data) {
        List<Conflict> conflicts = new ArrayList<>();
        if (data.noChildren() && !person.hasNoChildrenFlag() && !person.getChildren().isEmpty()) {
            conflicts.add(new Conflict(Conflict.Type.NO_CHILDREN, person, person.getChildren()));
        }
        if (data.noSiblings() && !person.hasNoSiblingsFlag() && !person.getSiblings().isEmpty()) {
            conflicts.add(new Conflict(Conflict.Type.NO_SIBLINGS, person, person.getSiblings()));
        }
        return conflicts;
    }

    // --- Editing persons ---------------------------------------------------

    /**
     * Writes the data into the person's GEDCOM data and reloads it.
     * Contradictions are kept (see {@link Conflict.Resolution#KEEP_BOTH}).
     *
     * @return {@code false} if nothing changed (then everything stays as it was)
     */
    public boolean updatePerson(Person person, PersonData data) {
        return updatePerson(person, data, Set.of(), null);
    }

    /**
     * Like {@link #updatePerson(Person, PersonData)}, all of it as a single undo step; in addition:
     * <ul>
     *   <li>the contradicting links are removed for the given conflict types
     *       ({@link Conflict.Resolution#FLAG_IS_RIGHT}): {@code NO_CHILDREN} removes the children from the person's
     *       families (and thus from the partner as well), {@code NO_SIBLINGS} the siblings from the parents'
     *       family;</li>
     *   <li>the media are changed (e.g. new images of the person added).</li>
     * </ul>
     *
     * @param removeConflictingLinks conflict types whose links are removed; empty for none
     * @param imageEdit              change to the media, or {@code null}
     */
    public boolean updatePerson(Person person, PersonData data, Set<Conflict.Type> removeConflictingLinks,
                                Consumer<ChronicleData> imageEdit) {
        return updatePerson(person, data, removeConflictingLinks, imageEdit, null);
    }

    /**
     * Like {@link #updatePerson(Person, PersonData, Set, Consumer)}, changing the family links in the same undo step
     * (the persons created for them are in {@link FamilyLinks#created()} afterwards).
     *
     * @param links changes to the family links, or {@code null}
     */
    public boolean updatePerson(Person person, PersonData data, Set<Conflict.Type> removeConflictingLinks,
                                Consumer<ChronicleData> imageEdit, FamilyLinks links) {
        boolean withLinks = links != null && !links.isEmpty();
        if (PersonData.of(person).equals(data) && removeConflictingLinks.isEmpty() && imageEdit == null
                && !withLinks) {
            return false;
        }
        List<LinkRemoval> removals = linkRemovals(person, removeConflictingLinks);
        Edit step = new Edit();
        if (withLinks) {
            step.touchRecords();
        }
        nodesOf(person).forEach(step::touch);
        // engagement, marriage and divorce live in the family records
        person.getSpouseFamilies().forEach(f -> step.touch(f.getNode()));
        List<Person> affected = new ArrayList<>(List.of(person));
        for (LinkRemoval r : removals) {
            step.touch(r.family().getNode());
            step.touch(r.child().getNode());
            if (!affected.contains(r.child())) {
                affected.add(r.child());
            }
        }
        if (imageEdit != null) {
            step.touchData();
        }

        PersonWriter.write(person, data);
        for (LinkRemoval r : removals) {
            removeLink(r.family().getNode(), "CHIL", r.child().getId());
            removeLink(r.child().getNode(), "FAMC", r.family().getId());
        }
        if (imageEdit != null) {
            imageEdit.accept(chronicleData);
        }

        reload(affected);
        if (withLinks) {
            applyLinks(step, person, links);
            step.touchedPersons().forEach(p -> p.load(resolveNotes(p.getNode())));
            relink();
            step.record(new EditDescription.EditPerson(person.getFullName()), person, step.touchedPersons());
            return true;
        }
        step.record(new EditDescription.EditPerson(person.getFullName()), person, List.copyOf(affected));
        return true;
    }

    // --- Adding and deleting persons ------------------------------------------

    /** How a new person is related to an existing one. */
    public enum Relation {
        FATHER, MOTHER, PARTNER, CHILD, SIBLING
    }

    /**
     * A new person who is already in the tree (so the edit dialog can show them with their family), but not yet an
     * undo step: {@link #commit} it with the entered data, or {@link #cancel()} it to remove every trace.
     */
    public final class NewPerson {
        private final Edit step;
        private final Person person;
        private final Person relative;
        private boolean done;

        private NewPerson(Edit step, Person person, Person relative) {
            this.step = step;
            this.person = person;
            this.relative = relative;
        }

        public Person person() {
            return person;
        }

        /**
         * Writes the data and records adding the person (with their families) as one undo step.
         *
         * @param mediaEdit change to the media in the same step (e.g. new images of the person), or {@code null}
         */
        public void commit(PersonData data, Consumer<ChronicleData> mediaEdit) {
            commit(data, mediaEdit, null);
        }

        /**
         * Like {@link #commit(PersonData, Consumer)}, changing further family links in the same undo step.
         *
         * @param links changes to the family links, or {@code null}
         */
        public void commit(PersonData data, Consumer<ChronicleData> mediaEdit, FamilyLinks links) {
            finish();
            if (mediaEdit != null) {
                step.touchData();
            }
            PersonWriter.write(person, data);
            if (mediaEdit != null) {
                mediaEdit.accept(chronicleData);
            }
            person.load(resolveNotes(person.getNode()));
            if (links != null && !links.isEmpty()) {
                applyLinks(step, person, links);
            }
            List.copyOf(person.getSpouseFamilies()).forEach(f -> placeBySex(f, person));
            reload(persons.values().stream().toList());
            step.record(new EditDescription.AddPerson(person.getFullName()), person, relative, step.touchedPersons());
        }

        /** Removes the person and everything added for them. */
        public void cancel() {
            finish();
            step.rollback();
        }

        private void finish() {
            if (done) {
                throw new IllegalStateException("Already committed or cancelled");
            }
            done = true;
        }
    }

    /** Starts adding a person who is not related to anyone yet. */
    public NewPerson addPerson() {
        Edit step = new Edit();
        step.touchRecords();
        GedcomNode node = newPersonRecord(Sex.UNKNOWN, "");
        build();
        return new NewPerson(step, persons.get(node.getXref()), null);
    }

    /**
     * Starts adding a relative of {@code relative}, linked at once (see {@link NewPerson}):
     * <ul>
     *   <li>{@code FATHER}/{@code MOTHER}: into the relative's parents' family (a new one if there is none);</li>
     *   <li>{@code PARTNER}: a new family of the two;</li>
     *   <li>{@code CHILD}: into {@code family}, or with {@code null} into a new family with the relative as only
     *       parent; the parents' "no children" flags are removed;</li>
     *   <li>{@code SIBLING}: into the relative's parents' family (a new one without parents if there is none); the
     *       "no siblings" flags of the children there are removed.</li>
     * </ul>
     * Sex and surname are suggested (father: male with the relative's surname, child: the father's surname, …).
     *
     * @param family for {@code CHILD}: one of the relative's partnerships, or {@code null}; ignored otherwise
     * @throws IllegalStateException if the relative already has that parent
     */
    public NewPerson addPerson(Person relative, Relation relation, Family family) {
        Family parents = relative.getParentFamilies().isEmpty() ? null : relative.getParentFamilies().get(0);
        if (relation == Relation.FATHER && parents != null && parents.getHusband() != null
                || relation == Relation.MOTHER && parents != null && parents.getWife() != null) {
            throw new IllegalStateException(relative.getId() + " already has a " + relation);
        }
        Edit step = new Edit();
        step.touchRecords();
        GedcomNode person = newPersonRecord(suggestedSex(relative, relation), suggestedSurname(relative, relation,
                family));
        switch (relation) {
            case FATHER, MOTHER -> {
                GedcomNode fam = parents != null ? touched(step, parents.getNode()) : newFamily(step);
                if (parents == null) {
                    linkChild(step, fam, relative.getNode());
                }
                linkSpouse(step, fam, relation == Relation.FATHER ? "HUSB" : "WIFE", person);
            }
            case PARTNER -> {
                String slot = slotOf(relative.getSex());
                GedcomNode fam = newFamily(step);
                linkSpouse(step, fam, slot, relative.getNode());
                linkSpouse(step, fam, slot.equals("HUSB") ? "WIFE" : "HUSB", person);
            }
            case CHILD -> {
                GedcomNode fam;
                if (family != null) {
                    fam = touched(step, family.getNode());
                    for (Person parent : new Person[] {family.getHusband(), family.getWife()}) {
                        if (parent != null && parent.hasNoChildrenFlag()) {
                            removeFlag(step, parent.getNode(), "NCHI");
                        }
                    }
                } else {
                    fam = newFamily(step);
                    linkSpouse(step, fam, slotOf(relative.getSex()), relative.getNode());
                    if (relative.hasNoChildrenFlag()) {
                        removeFlag(step, relative.getNode(), "NCHI");
                    }
                }
                linkChild(step, fam, person);
            }
            case SIBLING -> {
                GedcomNode fam = parents != null ? touched(step, parents.getNode()) : newFamily(step);
                if (parents == null) {
                    linkChild(step, fam, relative.getNode());
                }
                List<Person> siblings = parents != null ? parents.getChildren() : List.of(relative);
                for (Person sibling : siblings) {
                    if (sibling.hasNoSiblingsFlag()) {
                        removeFlag(step, sibling.getNode(), Person.NO_SIBLINGS_TAG);
                    }
                }
                linkChild(step, fam, person);
            }
        }
        build();
        step.touchedPersons().forEach(p -> p.load(resolveNotes(p.getNode())));
        return new NewPerson(step, persons.get(person.getXref()), relative);
    }

    /**
     * Deletes the person as one undo step: their record, every reference to them (in families and other records),
     * families left with at most one member, and their media tags and portrait.
     */
    public void deletePerson(Person person) {
        Person next = closestRelative(person);
        Edit step = new Edit();
        String name = person.getFullName();
        removePerson(step, person);
        build();
        List<Person> affected = step.touchedPersons();
        affected.forEach(p -> p.load(resolveNotes(p.getNode())));
        step.record(new EditDescription.DeletePerson(name), next, person, affected);
    }

    /** Removes the person with every reference, emptied families, media tags and portrait (part of a step). */
    private void removePerson(Edit step, Person person) {
        step.touchRecords();
        List<Family> families = allFamiliesOf(person);
        removeRecord(step, person.getNode());
        // families that no longer connect anyone
        for (Family family : families) {
            GedcomNode fam = family.getNode();
            long members = fam.getChildren().stream()
                    .filter(n -> n.getTag().equals("HUSB") || n.getTag().equals("WIFE") || n.getTag().equals("CHIL"))
                    .count();
            if (members <= 1 && records.contains(fam)) {
                removeRecord(step, fam);
            }
        }
        String id = person.getId();
        boolean tagged = chronicleData.getPortrait(id) != null
                || chronicleData.getMediaItems().stream().anyMatch(m -> m.shows(id));
        if (tagged) {
            step.touchData();
            chronicleData.removePortrait(id);
            for (MediaItem item : List.copyOf(chronicleData.getMediaItems())) {
                MediaItem without = item;
                for (MediaTag tag : item.tags()) {
                    if (tag.personId().equals(id)) {
                        without = without.withoutTag(tag);
                    }
                }
                if (without != item) {
                    chronicleData.replaceMediaItem(without);
                }
            }
        }
    }

    /** Partner, else parent, child or sibling, to show instead of a deleted person; {@code null} if none. */
    public static Person closestRelative(Person person) {
        for (Family family : person.getSpouseFamilies()) {
            if (family.getPartnerOf(person) != null) {
                return family.getPartnerOf(person);
            }
        }
        if (person.getFather() != null) {
            return person.getFather();
        }
        if (person.getMother() != null) {
            return person.getMother();
        }
        if (!person.getChildren().isEmpty()) {
            return person.getChildren().get(0);
        }
        return person.getSiblings().isEmpty() ? null : person.getSiblings().get(0);
    }

    /** {@code false} only for a father or mother the person already has (there is room for one each). */
    public static boolean canAdd(Person relative, Relation relation) {
        return switch (relation) {
            case FATHER -> relative.getFather() == null;
            case MOTHER -> relative.getMother() == null;
            default -> true;
        };
    }

    private static List<Family> allFamiliesOf(Person person) {
        List<Family> all = new ArrayList<>(person.getParentFamilies());
        all.addAll(person.getSpouseFamilies());
        return all;
    }

    /** Removes the record and every line in other records that points to it. */
    private void removeRecord(Edit step, GedcomNode record) {
        records.remove(record);
        String id = record.getXref();
        for (GedcomNode other : records) {
            if (pointsTo(other, id)) {
                step.touch(other);
                removePointers(other, id);
            }
        }
    }

    private static boolean pointsTo(GedcomNode node, String id) {
        return node.getChildren().stream().anyMatch(c -> c.getValue().trim().equals(id) || pointsTo(c, id));
    }

    private static void removePointers(GedcomNode node, String id) {
        for (GedcomNode child : List.copyOf(node.getChildren())) {
            if (child.getValue().trim().equals(id)) {
                node.removeChild(child);
            } else {
                removePointers(child, id);
            }
        }
    }

    private static Sex suggestedSex(Person relative, Relation relation) {
        return switch (relation) {
            case FATHER -> Sex.MALE;
            case MOTHER -> Sex.FEMALE;
            case PARTNER -> switch (relative.getSex()) {
                case MALE -> Sex.FEMALE;
                case FEMALE -> Sex.MALE;
                case UNKNOWN -> Sex.UNKNOWN;
            };
            case CHILD, SIBLING -> Sex.UNKNOWN;
        };
    }

    /** Father and siblings: the relative's surname; child: the father's (else the relative's); others: none. */
    private static String suggestedSurname(Person relative, Relation relation, Family family) {
        return switch (relation) {
            case FATHER -> relative.getSurname();
            case SIBLING -> relative.getFather() != null ? relative.getFather().getSurname() : relative.getSurname();
            case CHILD -> family != null && family.getHusband() != null ? family.getHusband().getSurname()
                    : relative.getSurname();
            case MOTHER, PARTNER -> "";
        };
    }

    /** Husband's line for men and unknown sex, wife's line for women. */
    private static String slotOf(Sex sex) {
        return sex == Sex.FEMALE ? "WIFE" : "HUSB";
    }

    /**
     * After the sex was entered: a new partner stands in the line that fits (a woman as {@code WIFE}), swapping
     * with the other partner unless both have the same sex.
     */
    private void placeBySex(Family family, Person person) {
        GedcomNode fam = family.getNode();
        String id = person.getId();
        String current = id.equals(fam.childValue("HUSB")) ? "HUSB" : "WIFE";
        String wanted = person.getSex() == Sex.UNKNOWN ? current : slotOf(person.getSex());
        if (wanted.equals(current)) {
            return;
        }
        Person other = family.getPartnerOf(person);
        if (other != null && other.getSex() == person.getSex()) {
            return;
        }
        fam.child(current).ifPresent(fam::removeChild);
        fam.child(wanted).ifPresent(fam::removeChild);
        insertSpouseLine(fam, wanted, id);
        if (other != null) {
            insertSpouseLine(fam, current, other.getId());
        }
        relink();
    }

    /** Partners' lines first, the husband's before the wife's. */
    private static void insertSpouseLine(GedcomNode fam, String tag, String id) {
        int index = tag.equals("WIFE") && fam.child("HUSB").isPresent()
                ? fam.getChildren().indexOf(fam.child("HUSB").get()) + 1 : 0;
        fam.insertChild(index, tag, id);
    }

    private static GedcomNode touched(Edit step, GedcomNode node) {
        step.touch(node);
        return node;
    }

    private static void removeFlag(Edit step, GedcomNode person, String tag) {
        step.touch(person);
        person.children(tag).forEach(person::removeChild);
    }

    private void linkSpouse(Edit step, GedcomNode fam, String tag, GedcomNode person) {
        step.touch(fam);
        step.touch(person);
        insertSpouseLine(fam, tag, person.getXref());
        person.addChild("FAMS", fam.getXref());
    }

    private void linkChild(Edit step, GedcomNode fam, GedcomNode person) {
        step.touch(fam);
        step.touch(person);
        fam.addChild("CHIL", person.getXref());
        person.addChild("FAMC", fam.getXref());
    }

    private GedcomNode newPersonRecord(Sex sex, String surname) {
        GedcomNode node = new GedcomNode(0, nextId("I"), "INDI", "");
        if (surname != null && !surname.isBlank()) {
            GedcomNode name = node.addChild("NAME", "/" + surname.trim() + "/");
            name.addChild("SURN", surname.trim());
        }
        if (sex != Sex.UNKNOWN) {
            node.addChild("SEX", sex.toGedcom());
        }
        insertRecord(node);
        return node;
    }

    private GedcomNode newFamily(Edit step) {
        GedcomNode fam = new GedcomNode(0, nextId("F"), "FAM", "");
        insertRecord(fam);
        step.touch(fam);
        return fam;
    }

    /** New records go before the trailer ({@code TRLR} must stay last). */
    private void insertRecord(GedcomNode record) {
        int trailer = records.isEmpty() || !records.get(records.size() - 1).getTag().equals("TRLR")
                ? records.size() : records.size() - 1;
        records.add(trailer, record);
    }

    private static final Pattern XREF_NUMBER = Pattern.compile("@([A-Z]+)(\\d+)@");

    /** The next free identifier with the prefix, e.g. {@code @I12@}: one more than the highest in use. */
    private String nextId(String prefix) {
        long highest = 0;
        for (GedcomNode record : records) {
            Matcher m = record.getXref() == null ? null : XREF_NUMBER.matcher(record.getXref());
            if (m != null && m.matches() && m.group(1).equals(prefix)) {
                highest = Math.max(highest, Long.parseLong(m.group(2)));
            }
        }
        return "@" + prefix + (highest + 1) + "@";
    }

    // --- Importing another chronicle -------------------------------------------------

    /** Identifier prefix by record type, for identifiers that do not look like {@code @I12@}. */
    private static final Map<String, String> PREFIXES = Map.of(
            "INDI", "I", "FAM", "F", "NOTE", "N", "SOUR", "S", "REPO", "R", "OBJE", "O");

    /** Details of a name or place that are part of its value: worthless once it is replaced by a different one. */
    private static final Set<String> VALUE_PARTS = Set.of("GIVN", "SURN", "SPFX", "NSFX", "MAP");

    /**
     * What an import added.
     *
     * @param persons number of new persons
     * @param merged  number of persons who were already here and got more data
     * @param first   the first new person, otherwise the first who got more data, or {@code null}
     */
    public record Imported(int persons, int merged, int families, int media, Person first) {
    }

    /**
     * Imports from another chronicle (or GEDCOM file) as one undo step: adds its new persons and families, each with a
     * new identifier, and gives the persons already here the data worked out by {@link ImportComparison#select}. The
     * other file's header (and with it its Chronicle Preferences and ID) is left out, so this chronicle's preferences
     * apply. Media tags and portraits follow the persons; a medium whose file this chronicle already has gets the
     * missing tags added. Own tags and portraits stay.
     *
     * @param name      the imported file's name without extension (for the undo tooltip)
     * @param selection what to import; compared with this chronicle as it is now
     * @param targets   for each medium (by its file there), the medium as it is to be stored here (file, title, size,
     *                  fingerprint; tags are ignored); media without a target are left out
     */
    public Imported importChronicle(String name, ImportSelection selection, Map<String, MediaItem> targets) {
        Map<String, Long> highest = new HashMap<>();
        for (GedcomNode record : records) {
            Matcher m = record.getXref() == null ? null : XREF_NUMBER.matcher(record.getXref());
            if (m != null && m.matches()) {
                highest.merge(m.group(1), Long.parseLong(m.group(2)), Math::max);
            }
        }
        Map<String, String> ids = new HashMap<>(selection.existing());
        for (GedcomNode record : selection.records()) {
            if (record.getXref() != null && !ids.containsKey(record.getXref())) {
                Matcher m = XREF_NUMBER.matcher(record.getXref());
                String prefix = m.matches() ? m.group(1) : PREFIXES.getOrDefault(record.getTag(), "X");
                ids.put(record.getXref(), "@" + prefix + highest.merge(prefix, 1L, Long::sum) + "@");
            }
        }
        Set<Person> old = new HashSet<>(persons.values());
        Set<Person> childless = old.stream().filter(p -> p.getChildren().isEmpty()).collect(Collectors.toSet());
        Set<Person> alone = old.stream().filter(p -> p.getSiblings().isEmpty()).collect(Collectors.toSet());

        Edit step = new Edit();
        step.touchRecords();
        step.touchData();
        List<GedcomNode> renumbered = new ArrayList<>();
        for (GedcomNode record : selection.records()) {
            GedcomNode node = renumber(record, ids);
            insertRecord(node);
            renumbered.add(node);
        }
        selection.changes().forEach(change -> apply(step, change, ids));
        // last: an event left without date and place disappears, unless something else was added to it
        for (ImportSelection.Change change : selection.changes()) {
            if (change instanceof ImportSelection.SetValue set) {
                enter(set);
            }
        }
        build();
        // "no children" and "no siblings" are no longer true for persons who just got some
        for (Person person : persons.values()) {
            boolean isNew = !old.contains(person);
            if (person.hasNoChildrenFlag() && (isNew ? person.getChildren().stream().anyMatch(old::contains)
                    : childless.contains(person) && !person.getChildren().isEmpty())) {
                removeFlag(step, person.getNode(), "NCHI");
            }
            if (person.hasNoSiblingsFlag() && (isNew ? person.getSiblings().stream().anyMatch(old::contains)
                    : alone.contains(person) && !person.getSiblings().isEmpty())) {
                removeFlag(step, person.getNode(), Person.NO_SIBLINGS_TAG);
            }
        }
        List<Person> touched = step.touchedPersons();
        reload(touched);
        int media = importMedia(selection.data(), targets, ids, old);

        List<Person> added = renumbered.stream()
                .filter(r -> r.getTag().equals("INDI") && r.getXref() != null)
                .map(r -> persons.get(r.getXref()))
                .toList();
        List<Person> merged = persons.values().stream().filter(p -> selection.mergedIds().contains(p.getId())).toList();
        Person first = !added.isEmpty() ? added.get(0) : !merged.isEmpty() ? merged.get(0) : null;
        Set<Person> affected = new LinkedHashSet<>(added);
        affected.addAll(touched);
        step.record(new EditDescription.ImportChronicle(name, added.size()), first, merged.contains(first) ? first : null,
                List.copyOf(affected));
        return new Imported(added.size(), merged.size(), selection.families(), media, first);
    }

    private static void apply(Edit step, ImportSelection.Change change, Map<String, String> ids) {
        step.touch(change.root());
        if (change instanceof ImportSelection.Add add) {
            add.parent().addChild(renumber(add.line(), ids));
        } else if (change instanceof ImportSelection.Replace replace) {
            GedcomNode target = replace.target();
            GedcomNode line = renumber(replace.line(), ids);
            target.setValue(line.getValue());
            for (GedcomNode detail : List.copyOf(target.getChildren())) {
                if (line.child(detail.getTag()).isPresent()
                        || replace.otherValue() && VALUE_PARTS.contains(detail.getTag())) {
                    target.removeChild(detail);
                }
            }
            line.getChildren().forEach(target::addChild);
        } else if (change instanceof ImportSelection.Link link) {
            String id = ids.get(link.otherId());
            GedcomNode root = link.root();
            if (root.children(link.tag()).stream().anyMatch(n -> n.getValue().equals(id))) {
                return;
            }
            if (link.tag().equals("HUSB") || link.tag().equals("WIFE")) {
                insertSpouseLine(root, link.tag(), id);
            } else {
                root.addChild(link.tag(), id);
            }
        } else if (change instanceof ImportSelection.Unlink unlink) {
            unlink.root().children(unlink.tag()).stream().filter(n -> n.getValue().equals(unlink.ownId())).toList()
                    .forEach(unlink.root()::removeChild);
        }
    }

    /** Puts the value entered by the user in place; the record was already touched. */
    private void enter(ImportSelection.SetValue set) {
        GedcomNode root = set.root();
        GedcomNode target = set.target();
        String value = set.value() == null ? "" : set.value().trim();
        GedcomNode name = root.child("NAME").orElse(null);
        if (target.getTag().equals("NAME") && target != name) {
            PersonWriter.writeBirthName(root, name, persons.get(root.getXref()).getGivenName(), value);
            return;
        }
        if (value.isEmpty() && target != name) {
            removeLine(root, target);
            return;
        }
        target.setValue(value);
        VALUE_PARTS.forEach(tag -> target.children(tag).forEach(target::removeChild));
        if (target == name) {
            int slash = value.indexOf('/');
            target.setChildValue("GIVN", slash < 0 ? value : value.substring(0, slash));
            target.setChildValue("SURN", slash < 0 ? "" : value.substring(slash + 1).replace("/", ""));
        }
    }

    /** Events that say something even without date and place (deceased, married, divorced). */
    private static final Set<String> MEANINGFUL_WHEN_EMPTY = Set.of("DEAT", "MARR", "DIV");

    /** Removes a line somewhere below {@code parent}, and the event it was in if that is empty then. */
    private static boolean removeLine(GedcomNode parent, GedcomNode line) {
        for (GedcomNode child : List.copyOf(parent.getChildren())) {
            if (child == line) {
                parent.removeChild(child);
                return true;
            }
            if (removeLine(child, line)) {
                if (child.getChildren().isEmpty() && child.getValue().isBlank()
                        && !MEANINGFUL_WHEN_EMPTY.contains(child.getTag())) {
                    parent.removeChild(child);
                }
                return true;
            }
        }
        return false;
    }

    /** Adds the media with their tags and portraits; @return their number. */
    private int importMedia(ChronicleData data, Map<String, MediaItem> targets, Map<String, String> ids,
                            Set<Person> old) {
        int media = 0;
        Map<String, MediaItem> added = new LinkedHashMap<>();
        for (MediaItem item : data.getMediaItems()) {
            MediaItem target = targets.get(item.file());
            if (target == null) {
                continue;
            }
            MediaItem stored = added.containsKey(target.file()) ? added.get(target.file())
                    : chronicleData.getMediaItem(target.file());
            if (stored == null) {
                stored = new MediaItem(target.file(), item.title(), List.of(), target.size(), target.fingerprint(),
                        item.quarterTurns(), item.details());
            } else {
                stored = stored.withDetails(stored.details().completedBy(item.details()));
            }
            for (MediaTag tag : item.tags()) {
                Person person = persons.get(ids.get(tag.personId()));
                if (person != null && !(old.contains(person) && stored.shows(person.getId()))) {
                    // the same photo may be turned differently here
                    stored = stored.withTag(new MediaTag(person.getId(), tag.x(), tag.y(), tag.moments())
                            .turned(stored.quarterTurns() - item.quarterTurns()));
                }
            }
            added.put(target.file(), stored);
            media++;
        }
        for (MediaItem item : added.values()) {
            if (chronicleData.getMediaItem(item.file()) != null) {
                chronicleData.replaceMediaItem(item);
            } else {
                chronicleData.addMediaItem(item);
            }
        }
        for (Portrait portrait : data.getPortraits()) {
            Person person = persons.get(ids.get(portrait.personId()));
            MediaItem target = targets.get(portrait.file());
            if (person != null && target != null && chronicleData.getPortrait(person.getId()) == null) {
                int turns = chronicleData.getMediaItem(target.file()).quarterTurns()
                        - data.getMediaItem(portrait.file()).quarterTurns();
                chronicleData.setPortrait(new Portrait(person.getId(), target.file(), portrait.x(), portrait.y(),
                        portrait.size()).turned(turns));
            }
        }
        return media;
    }

    /** {@code node} with its identifier and every pointer to an imported record replaced by the new identifier. */
    private static GedcomNode renumber(GedcomNode node, Map<String, String> ids) {
        String xref = node.getXref() == null ? null : ids.getOrDefault(node.getXref(), node.getXref());
        String value = node.getValue();
        GedcomNode copy = new GedcomNode(node.getLevel(), xref, node.getTag(),
                value != null ? ids.getOrDefault(value.trim(), value) : null);
        for (GedcomNode child : node.getChildren()) {
            copy.addChild(renumber(child, ids));
        }
        return copy;
    }

    // --- Family links from the edit dialog --------------------------------------------

    /** Why a person cannot be linked as a relative (see {@link #linkProblem}). */
    public enum LinkProblem {
        /** The person themselves. */
        SELF,
        /** Already linked as father, mother, partner, child or sibling. */
        ALREADY_RELATED,
        /** As child or sibling: already has parents of their own (and, for a sibling, so has the person). */
        HAS_PARENTS,
        /** An ancestor of the person (cannot be their child, sibling or partner). */
        ANCESTOR,
        /** A descendant of the person (cannot be their parent, sibling or partner). */
        DESCENDANT
    }

    /** Why {@code candidate} cannot become the person's {@code relation}, or empty if they can. */
    public static Optional<LinkProblem> linkProblem(Person person, Relation relation, Person candidate) {
        if (candidate == person) {
            return Optional.of(LinkProblem.SELF);
        }
        if (directRelatives(person).contains(candidate)) {
            return Optional.of(LinkProblem.ALREADY_RELATED);
        }
        boolean ancestor = isAncestor(candidate, person);
        boolean descendant = isAncestor(person, candidate);
        return switch (relation) {
            case FATHER, MOTHER -> descendant ? Optional.of(LinkProblem.DESCENDANT) : Optional.empty();
            case CHILD -> !candidate.getParentFamilies().isEmpty() ? Optional.of(LinkProblem.HAS_PARENTS)
                    : ancestor ? Optional.of(LinkProblem.ANCESTOR) : Optional.empty();
            case SIBLING -> !candidate.getParentFamilies().isEmpty() && !person.getParentFamilies().isEmpty()
                    ? Optional.of(LinkProblem.HAS_PARENTS)
                    : ancestor ? Optional.of(LinkProblem.ANCESTOR)
                    : descendant ? Optional.of(LinkProblem.DESCENDANT) : Optional.empty();
            case PARTNER -> ancestor ? Optional.of(LinkProblem.ANCESTOR)
                    : descendant ? Optional.of(LinkProblem.DESCENDANT) : Optional.empty();
        };
    }

    /**
     * Whether {@code candidate} is worth suggesting as the person's {@code relation} (user's wish): a father must be a
     * man and a mother a woman, both born before the person; a child must be born after the person. A missing or
     * imprecise birth date only excludes someone when the order is certain. Other relations: always.
     */
    public static boolean fitsAs(Person person, Relation relation, Person candidate) {
        return switch (relation) {
            case FATHER -> candidate.getSex() == Sex.MALE && !certainlyNotBornBefore(candidate, person);
            case MOTHER -> candidate.getSex() == Sex.FEMALE && !certainlyNotBornBefore(candidate, person);
            case CHILD -> !certainlyNotBornBefore(person, candidate);
            case PARTNER, SIBLING -> true;
        };
    }

    /** {@code true} if both birth dates are known well enough that {@code a} was not born before {@code b}. */
    private static boolean certainlyNotBornBefore(Person a, Person b) {
        Age.Span first = birthSpan(a);
        Age.Span second = birthSpan(b);
        return first != null && second != null && first.earliest() != null && second.latest() != null
                && !first.earliest().isBefore(second.latest());
    }

    private static Age.Span birthSpan(Person person) {
        return person.getBirth() == null ? null : Age.Span.parse(person.getBirth().date());
    }

    /** Parents, partners, children and siblings. */
    private static List<Person> directRelatives(Person person) {
        List<Person> all = new ArrayList<>();
        for (Family family : person.getParentFamilies()) {
            addIfPresent(all, family.getHusband());
            addIfPresent(all, family.getWife());
        }
        for (Family family : person.getSpouseFamilies()) {
            addIfPresent(all, family.getPartnerOf(person));
        }
        all.addAll(person.getChildren());
        all.addAll(person.getSiblings());
        return all;
    }

    private static void addIfPresent(List<Person> list, Person person) {
        if (person != null) {
            list.add(person);
        }
    }

    /** Whether {@code ancestor} is a parent, grandparent, … of {@code person}. */
    private static boolean isAncestor(Person ancestor, Person person) {
        List<Person> queue = new ArrayList<>(List.of(person));
        Set<Person> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        while (!queue.isEmpty()) {
            Person current = queue.remove(queue.size() - 1);
            for (Family family : current.getParentFamilies()) {
                for (Person parent : new Person[] {family.getHusband(), family.getWife()}) {
                    if (parent == ancestor) {
                        return true;
                    }
                    if (parent != null && seen.add(parent)) {
                        queue.add(parent);
                    }
                }
            }
        }
        return false;
    }

    /** Removes and adds the links (part of the caller's step; the person's data are already written). */
    private void applyLinks(Edit step, Person person, FamilyLinks links) {
        step.touchRecords();
        reload(List.of(person)); // the sex just entered decides the partner's line
        for (Person other : links.deletes()) {
            removePerson(step, other);
            build();
        }
        for (Person other : links.unlinks()) {
            unlink(step, person, other);
            build();
        }
        List<FamilyLinks.Link> todo = new ArrayList<>(links.links());
        linkCommonParents(step, person, todo);
        for (FamilyLinks.Link link : todo) {
            Person other = link.existing();
            if (other == null) {
                other = createFor(step, person, link);
                links.addCreated(other, link.relation());
            }
            link(step, person, link.relation(), other, link.family(), link.partnership());
            build();
        }
    }

    /**
     * Father and mother entered together for a person without parents, who already are partners: the person
     * becomes a child of their family instead of getting a second family of the two.
     */
    private void linkCommonParents(Edit step, Person person, List<FamilyLinks.Link> todo) {
        if (!person.getParentFamilies().isEmpty()) {
            return;
        }
        FamilyLinks.Link father = todo.stream().filter(l -> l.relation() == Relation.FATHER && l.existing() != null)
                .findFirst().orElse(null);
        FamilyLinks.Link mother = todo.stream().filter(l -> l.relation() == Relation.MOTHER && l.existing() != null)
                .findFirst().orElse(null);
        if (father == null || mother == null) {
            return;
        }
        for (Family family : father.existing().getSpouseFamilies()) {
            if (family.getHusband() == father.existing() && family.getWife() == mother.existing()) {
                linkChild(step, family.getNode(), person.getNode());
                todo.remove(father);
                todo.remove(mother);
                build();
                return;
            }
        }
    }

    /** A new person with the typed name and the suggested sex (a single word gets the suggested surname). */
    private Person createFor(Edit step, Person person, FamilyLinks.Link link) {
        String[] name = FamilyLinks.split(link.newName());
        String surname = name[1].isEmpty() ? suggestedSurname(person, link.relation(), link.family()) : name[1];
        GedcomNode node = newPersonRecord(suggestedSex(person, link.relation()), surname);
        if (!name[0].isEmpty()) {
            GedcomNode nameNode = node.child("NAME").orElseGet(() -> node.insertChild(0, "NAME", ""));
            nameNode.setValue(surname == null || surname.isBlank() ? name[0] : name[0] + " /" + surname.trim() + "/");
            nameNode.setChildValue("GIVN", name[0]);
        }
        step.touch(node);
        build();
        return persons.get(node.getXref());
    }

    /** Links {@code other} as the person's {@code relation} (see {@link FamilyLinks.Link}). */
    private void link(Edit step, Person person, Relation relation, Person other, Family family,
                      PersonData.Partnership partnership) {
        switch (relation) {
            case FATHER, MOTHER -> {
                String slot = relation == Relation.FATHER ? "HUSB" : "WIFE";
                Family parents = person.getParentFamilies().isEmpty() ? null : person.getParentFamilies().get(0);
                if (parents != null && parents.getNode().child(slot).isPresent()) {
                    throw new IllegalStateException(person.getId() + " already has a " + relation);
                }
                GedcomNode fam = parents != null ? parents.getNode() : newFamily(step);
                linkSpouse(step, fam, slot, other.getNode());
                if (parents == null) {
                    linkChild(step, fam, person.getNode());
                }
            }
            case PARTNER -> {
                String otherSlot = person.getSex() == Sex.UNKNOWN ? slotOf(other.getSex())
                        : opposite(slotOf(person.getSex()));
                GedcomNode fam = newFamily(step);
                linkSpouse(step, fam, opposite(otherSlot), person.getNode());
                linkSpouse(step, fam, otherSlot, other.getNode());
                if (partnership != null) {
                    PersonWriter.writePartnership(fam, partnership);
                }
            }
            case CHILD -> {
                GedcomNode fam;
                if (family != null && !records.contains(family.getNode())) {
                    family = null; // the partnership was removed by an unlink in the same edit
                }
                if (family != null) {
                    fam = touched(step, family.getNode());
                    for (Person parent : new Person[] {family.getHusband(), family.getWife()}) {
                        if (parent != null && parent.hasNoChildrenFlag()) {
                            removeFlag(step, parent.getNode(), "NCHI");
                        }
                    }
                } else {
                    Family alone = person.getSpouseFamilies().stream()
                            .filter(f -> f.getPartnerOf(person) == null).findFirst().orElse(null);
                    if (alone != null) {
                        fam = touched(step, alone.getNode());
                    } else {
                        fam = newFamily(step);
                        linkSpouse(step, fam, slotOf(person.getSex()), person.getNode());
                    }
                    if (person.hasNoChildrenFlag()) {
                        removeFlag(step, person.getNode(), "NCHI");
                    }
                }
                linkChild(step, fam, other.getNode());
            }
            case SIBLING -> {
                Family own = person.getParentFamilies().isEmpty() ? null : person.getParentFamilies().get(0);
                Family theirs = other.getParentFamilies().isEmpty() ? null : other.getParentFamilies().get(0);
                Family shared = own != null ? own : theirs;
                GedcomNode fam;
                List<Person> children = new ArrayList<>(List.of(person, other));
                if (shared != null) {
                    fam = touched(step, shared.getNode());
                    children.addAll(shared.getChildren());
                    linkChild(step, fam, (own != null ? other : person).getNode());
                } else {
                    fam = newFamily(step);
                    linkChild(step, fam, person.getNode());
                    linkChild(step, fam, other.getNode());
                }
                for (Person child : children) {
                    if (child.hasNoSiblingsFlag()) {
                        removeFlag(step, child.getNode(), Person.NO_SIBLINGS_TAG);
                    }
                }
            }
        }
    }

    /**
     * Removes every direct link between the person and {@code other} in the person's families (other as parent,
     * partner, child or sibling); families left with at most one member are removed.
     */
    private void unlink(Edit step, Person person, Person other) {
        String id = other.getId();
        for (Family family : allFamiliesOf(person)) {
            GedcomNode fam = family.getNode();
            boolean spouse = family.getHusband() == other || family.getWife() == other;
            boolean child = family.getChildren().contains(other);
            if (!spouse && !child) {
                continue;
            }
            step.touch(fam);
            step.touch(other.getNode());
            if (spouse) {
                removeLink(fam, "HUSB", id);
                removeLink(fam, "WIFE", id);
                removeLink(other.getNode(), "FAMS", family.getId());
            }
            if (child) {
                removeLink(fam, "CHIL", id);
                removeLink(other.getNode(), "FAMC", family.getId());
            }
            long members = fam.getChildren().stream()
                    .filter(n -> n.getTag().equals("HUSB") || n.getTag().equals("WIFE") || n.getTag().equals("CHIL"))
                    .count();
            if (members <= 1) {
                removeRecord(step, fam);
            }
        }
    }

    private static String opposite(String slot) {
        return slot.equals("HUSB") ? "WIFE" : "HUSB";
    }

    /** Own header field: the chronicle's fixed ID (see {@link #ensureChronicleId}). */
    public static final String ID_TAG = "_FTV_ID";
    /** Own header field: name days used, {@code Y} or {@code N} (see {@link ChroniclePreferences}). */
    public static final String NAME_DAYS_TAG = "_FTV_NAMEDAYS";
    /** Own header field: the name day calendar, the name of a {@link NameDays.Calendar}. */
    public static final String NAME_DAY_CALENDAR_TAG = "_FTV_NAMEDAY_CALENDAR";
    /** Own header field: what happens to added media, the name of a {@link MediaStorage}. */
    public static final String MEDIA_TAG = "_FTV_MEDIA";

    private Optional<GedcomNode> header() {
        return records.stream().filter(r -> r.getTag().equals("HEAD")).findFirst();
    }

    /** The header, created as the first record if the tree has none (e.g. a new chronicle). */
    private GedcomNode headerOrNew() {
        return header().orElseGet(() -> {
            GedcomNode head = new GedcomNode(0, null, "HEAD", "");
            records.add(0, head);
            return head;
        });
    }

    /** The chronicle's fixed ID from the header, or {@code null}. */
    public String getChronicleId() {
        String id = header().map(h -> h.childValue(ID_TAG)).orElse(null);
        return id == null || id.isBlank() ? null : id;
    }

    /**
     * Gives the chronicle an ID if it has none. Not a change of the user's data and no undo step: call it right
     * after loading, before any edit, so every undo step already contains it.
     *
     * @return the chronicle's ID (the existing one, or {@code id})
     */
    public String ensureChronicleId(String id) {
        String existing = getChronicleId();
        if (existing != null) {
            return existing;
        }
        headerOrNew().setChildValue(ID_TAG, id);
        return id;
    }

    /** The Chronicle Preferences; a value the chronicle does not store yet comes from {@code defaults}. */
    public ChroniclePreferences getPreferences(ChroniclePreferences defaults) {
        GedcomNode head = header().orElse(null);
        if (head == null) {
            return defaults;
        }
        String nameDays = head.childValue(NAME_DAYS_TAG);
        NameDays.Calendar calendar = defaults.calendar();
        String stored = head.childValue(NAME_DAY_CALENDAR_TAG);
        for (NameDays.Calendar c : NameDays.Calendar.values()) {
            if (c.name().equals(stored)) {
                calendar = c;
            }
        }
        return new ChroniclePreferences(nameDays == null || nameDays.isBlank() ? defaults.nameDays()
                : nameDays.trim().equalsIgnoreCase("Y"), calendar, mediaStorage(head, defaults.media()));
    }

    /** What happens to added media files (Chronicle Preferences); {@link MediaStorage#COPY} if not stored. */
    public MediaStorage getMediaStorage() {
        return mediaStorage(header().orElse(null), MediaStorage.COPY);
    }

    private static MediaStorage mediaStorage(GedcomNode head, MediaStorage fallback) {
        String stored = head == null ? null : head.childValue(MEDIA_TAG);
        for (MediaStorage storage : MediaStorage.values()) {
            if (storage.name().equals(stored)) {
                return storage;
            }
        }
        return fallback;
    }

    /**
     * Stores the Chronicle Preferences in the header as one undo step; with {@code removeNameDays} the persons'
     * name days are removed in the same step (when name days are switched off).
     *
     * @return {@code false} if nothing changed
     */
    public boolean setPreferences(ChroniclePreferences preferences, boolean removeNameDays) {
        GedcomNode head = header().orElse(null);
        String nameDays = preferences.nameDays() ? "Y" : "N";
        String calendar = preferences.calendar().name();
        String media = preferences.media().name();
        List<Person> affected = removeNameDays
                ? persons.values().stream().filter(p -> p.getNameDay() != null).toList() : List.of();
        if (head != null && nameDays.equals(head.childValue(NAME_DAYS_TAG))
                && calendar.equals(head.childValue(NAME_DAY_CALENDAR_TAG)) && media.equals(head.childValue(MEDIA_TAG))
                && affected.isEmpty()) {
            return false;
        }
        Edit step = new Edit();
        if (head == null) {
            step.touchRecords();
        } else {
            step.touch(head);
        }
        head = headerOrNew();
        head.setChildValue(NAME_DAYS_TAG, nameDays);
        head.setChildValue(NAME_DAY_CALENDAR_TAG, calendar);
        head.setChildValue(MEDIA_TAG, media);
        affected.forEach(p -> step.touch(p.getNode()));
        affected.forEach(p -> p.getNode().child(Person.NAME_DAY_TAG).ifPresent(p.getNode()::removeChild));
        reload(affected);
        step.record(new EditDescription.ChroniclePreferencesChanged(), null, affected);
        return true;
    }

    /** Number of persons with a name day. */
    public long countNameDays() {
        return persons.values().stream().filter(p -> p.getNameDay() != null).count();
    }

    /**
     * Removes the name days of all persons as one undo step.
     *
     * @return {@code false} if no person had a name day
     */
    public boolean removeNameDays() {
        List<Person> affected = persons.values().stream().filter(p -> p.getNameDay() != null).toList();
        if (affected.isEmpty()) {
            return false;
        }
        Edit step = new Edit();
        affected.forEach(p -> step.touch(p.getNode()));
        affected.forEach(p -> p.getNode().child(Person.NAME_DAY_TAG).ifPresent(p.getNode()::removeChild));
        reload(affected);
        step.record(new EditDescription.RemoveNameDays(), null, affected);
        return true;
    }

    /** Like {@link #setPlaceCoordinates(Map)} for one place. */
    public boolean setPlaceCoordinates(String place, double latitude, double longitude) {
        return setPlaceCoordinates(Map.of(place, new Coordinates(latitude, longitude)));
    }

    /**
     * Adds coordinates to all events (of persons and families) and media whose place is exactly one of
     * the places and that have none yet ({@code PLAC → MAP → LATI/LONG}, GEDCOM 5.5.1).
     * One undo step for all places together.
     *
     * @return {@code false} if no event and no medium was affected
     */
    public boolean setPlaceCoordinates(Map<String, Coordinates> places) {
        Map<String, Coordinates> wanted = new HashMap<>();
        places.forEach((place, point) -> wanted.put(place.trim(), point));
        List<GedcomNode> records = new ArrayList<>();
        persons.values().forEach(p -> records.add(p.getNode()));
        families.values().forEach(f -> records.add(f.getNode()));
        Edit step = new Edit();
        for (GedcomNode record : records) {
            for (GedcomNode event : record.getChildren()) {
                GedcomNode plac = event.child("PLAC").orElse(null);
                Coordinates point = plac == null ? null : wanted.get(plac.getValue().trim());
                if (point != null && plac.child("MAP").isEmpty()) {
                    step.touch(record);
                    GedcomNode map = plac.addChild("MAP", "");
                    map.addChild("LATI", coordinate(point.latitude(), 'N', 'S'));
                    map.addChild("LONG", coordinate(point.longitude(), 'E', 'W'));
                }
            }
        }
        List<MediaItem> located = chronicleData.getMediaItems().stream()
                .filter(i -> i.details().point() == null && wanted.containsKey(i.details().place())).toList();
        if (step.nodesUnchanged() && located.isEmpty()) {
            return false;
        }
        if (!located.isEmpty()) {
            step.touchData();
            located.forEach(i -> chronicleData.replaceMediaItem(
                    i.withDetails(i.details().withPoint(wanted.get(i.details().place())))));
        }
        List<Person> affected = persons.values().stream().filter(p -> step.touches(p.getNode())).toList();
        reload(persons.values().stream().toList());
        EditDescription description = new EditDescription.PlaceCoordinates(
                wanted.size() == 1 ? wanted.keySet().iterator().next() : null, wanted.size());
        step.record(description, null, affected);
        return true;
    }

    /** GEDCOM coordinate, e.g. {@code N48.40108}. */
    private static String coordinate(double value, char positive, char negative) {
        return (value < 0 ? negative : positive) + String.format(java.util.Locale.ROOT, "%.5f", Math.abs(value));
    }

    /** A child to be removed from a family. */
    private record LinkRemoval(Family family, Person child) {
    }

    private static List<LinkRemoval> linkRemovals(Person person, Set<Conflict.Type> types) {
        List<LinkRemoval> removals = new ArrayList<>();
        if (types.contains(Conflict.Type.NO_CHILDREN)) {
            for (Family family : person.getSpouseFamilies()) {
                family.getChildren().forEach(c -> removals.add(new LinkRemoval(family, c)));
            }
        }
        if (types.contains(Conflict.Type.NO_SIBLINGS)) {
            for (Family family : person.getParentFamilies()) {
                family.getChildren().stream()
                        .filter(c -> c != person)
                        .forEach(c -> removals.add(new LinkRemoval(family, c)));
            }
        }
        return removals;
    }

    private static void removeLink(GedcomNode node, String tag, String target) {
        node.children(tag).stream()
                .filter(n -> n.getValue().trim().equals(target))
                .forEach(node::removeChild);
    }

    /**
     * One undo step being made: {@link #touch} every node (and with {@link #touchData} the chronicle data) <em>before
     * </em> changing it, then change them and {@link #record} the step. Undo restores the copies taken by touch.
     */
    private final class Edit {
        private final List<GedcomNode> nodes = new ArrayList<>();
        private final List<GedcomNode> before = new ArrayList<>();
        private ChronicleData dataBefore;
        private List<GedcomNode> recordsBefore;

        /** Keeps a copy of {@code node} as it is now (only the first time for the same node). */
        void touch(GedcomNode node) {
            if (!touches(node)) {
                nodes.add(node);
                before.add(node.deepCopy());
            }
        }

        /** Keeps the list of records as it is now (before adding or removing records). */
        void touchRecords() {
            if (recordsBefore == null) {
                recordsBefore = List.copyOf(records);
            }
        }

        /** The persons whose records were touched and still exist. */
        List<Person> touchedPersons() {
            return persons.values().stream().filter(p -> touches(p.getNode())).toList();
        }

        /** Undoes everything touched so far without recording a step. */
        void rollback() {
            for (int i = 0; i < nodes.size(); i++) {
                nodes.get(i).restoreFrom(before.get(i));
            }
            if (dataBefore != null) {
                chronicleData.restoreFrom(dataBefore);
            }
            if (recordsBefore != null) {
                restoreRecords(recordsBefore);
            } else {
                reload(persons.values().stream().filter(p -> touches(p.getNode())).toList());
            }
        }

        /** Keeps a copy of the chronicle data as it is now. */
        void touchData() {
            if (dataBefore == null) {
                dataBefore = chronicleData.copy();
            }
        }

        boolean touches(GedcomNode node) {
            return nodes.stream().anyMatch(n -> n == node);
        }

        boolean nodesUnchanged() {
            return nodes.isEmpty();
        }

        boolean dataUnchanged() {
            return dataBefore == null || dataBefore.equals(chronicleData);
        }

        /**
         * Stores the step in the history.
         *
         * @param person   the edited person (shown afterwards), or {@code null}
         * @param affected all persons whose data changed (reloaded on undo/redo)
         */
        void record(EditDescription description, Person person, List<Person> affected) {
            record(description, person, person, affected);
        }

        /** Like {@link #record(EditDescription, Person, List)}, showing {@code undoPerson} after undo. */
        void record(EditDescription description, Person person, Person undoPerson, List<Person> affected) {
            List<EditHistory.NodeChange> changes = new ArrayList<>();
            for (int i = 0; i < nodes.size(); i++) {
                changes.add(new EditHistory.NodeChange(nodes.get(i), before.get(i), nodes.get(i).deepCopy()));
            }
            history.record(description, changes, person, undoPerson, affected, dataBefore,
                    dataBefore != null ? chronicleData.copy() : null,
                    recordsBefore != null ? new EditHistory.RecordList(recordsBefore, List.copyOf(records)) : null);
        }
    }

    /** All records of the file in original order. */
    public List<GedcomNode> getRecords() {
        return Collections.unmodifiableList(records);
    }

    public Collection<Person> getPersons() {
        return Collections.unmodifiableCollection(persons.values());
    }

    public Collection<Family> getFamilies() {
        return Collections.unmodifiableCollection(families.values());
    }

    public Person getPerson(String id) {
        return persons.get(id);
    }

    Family getFamily(String id) {
        return families.get(id);
    }
}
