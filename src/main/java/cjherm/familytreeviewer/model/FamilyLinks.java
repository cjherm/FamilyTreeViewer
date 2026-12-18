package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Changes to a person's family links entered in the edit dialog, applied together with the person's data as one
 * undo step ({@link FamilyTree#updatePerson(Person, PersonData, java.util.Set, java.util.function.Consumer,
 * FamilyLinks)}, {@link FamilyTree.NewPerson#commit(PersonData, java.util.function.Consumer, FamilyLinks)}).
 * Links are removed first, then added in the order given. Check new links with {@link FamilyTree#linkProblem}
 * first.
 */
public final class FamilyLinks {

    /**
     * A link to add.
     *
     * @param relation what the other person is to the edited one
     * @param existing the person to link, or {@code null} for a new person named {@code newName}
     * @param newName  name of the new person as typed ("Anna Maria Schmidt": the last word is the surname)
     * @param family   for {@code CHILD}: the partnership the child belongs to, or {@code null} for a child without
     *                 a known other parent; ignored otherwise
     * @param partnership for {@code PARTNER}: engagement, marriage and divorce of the new partnership (its family ID
     *                 is ignored), or {@code null}; ignored otherwise
     */
    public record Link(FamilyTree.Relation relation, Person existing, String newName, Family family,
                       PersonData.Partnership partnership) {
    }

    /** A person created for a link: they only have a name (and a suggested sex) so far. */
    public record Created(Person person, FamilyTree.Relation relation) {
    }

    private final List<Person> deletes = new ArrayList<>();
    private final List<Person> unlinks = new ArrayList<>();
    private final List<Link> links = new ArrayList<>();
    private final List<Created> created = new ArrayList<>();

    /** Removes every direct link to {@code other} (as parent, partner, child or sibling); the person stays. */
    public FamilyLinks unlink(Person other) {
        unlinks.add(other);
        return this;
    }

    /** Deletes {@code other} from the chronicle altogether (like "Delete person"), before any other change. */
    public FamilyLinks delete(Person other) {
        deletes.add(other);
        return this;
    }

    /** Links an existing person. */
    public FamilyLinks link(FamilyTree.Relation relation, Person existing, Family family) {
        links.add(new Link(relation, existing, null, family, null));
        return this;
    }

    /** Links an existing person as a new partner, with the dates of the partnership ({@code null}: none). */
    public FamilyLinks linkPartner(Person existing, PersonData.Partnership partnership) {
        links.add(new Link(FamilyTree.Relation.PARTNER, existing, null, null, partnership));
        return this;
    }

    /** Creates a person with this name and links them. */
    public FamilyLinks linkNew(FamilyTree.Relation relation, String name, Family family) {
        links.add(new Link(relation, null, name.trim(), family, null));
        return this;
    }

    /** Creates a person with this name and links them as a new partner, with the dates of the partnership. */
    public FamilyLinks linkNewPartner(String name, PersonData.Partnership partnership) {
        links.add(new Link(FamilyTree.Relation.PARTNER, null, name.trim(), null, partnership));
        return this;
    }

    public boolean isEmpty() {
        return deletes.isEmpty() && unlinks.isEmpty() && links.isEmpty();
    }

    /** The persons created when the links were applied, in the order of the links. */
    public List<Created> created() {
        return Collections.unmodifiableList(created);
    }

    List<Person> deletes() {
        return deletes;
    }

    List<Person> unlinks() {
        return unlinks;
    }

    List<Link> links() {
        return links;
    }

    void addCreated(Person person, FamilyTree.Relation relation) {
        created.add(new Created(person, relation));
    }

    /** Given names and surname of a typed name: the last word is the surname, a single word is the given name. */
    static String[] split(String name) {
        String trimmed = name.trim().replaceAll("\\s+", " ");
        int space = trimmed.lastIndexOf(' ');
        return space < 0 ? new String[] {trimmed, ""}
                : new String[] {trimmed.substring(0, space), trimmed.substring(space + 1)};
    }
}
