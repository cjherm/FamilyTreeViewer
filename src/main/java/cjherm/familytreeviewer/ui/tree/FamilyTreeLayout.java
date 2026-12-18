package cjherm.familytreeviewer.ui.tree;

import cjherm.familytreeviewer.model.FamilyCircle;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Sex;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where the cards and lines of the family tree page go (no JavaFX, so it can be tested). x = 0 is the
 * centre of the person in the middle, y = 0 the top of the highest row. Rows from top to bottom:
 * grandparents, parents, the person with partners and the next older/younger sibling, children per
 * partnership, grandchildren below each child.
 * <p>
 * Every recorded person in the ancestor rows shows two parents (user's wish): the person in the middle always has
 * a father and a mother slot, each recorded parent two grandparent slots. A missing one is a dashed
 * {@link Placeholder}; a placeholder has no parents of its own (otherwise the tree would never end). Each partner
 * shows their two parents too (parents-in-law), in the parents' row outside the person's own parents.
 */
final class FamilyTreeLayout {

    static final double CARD_WIDTH = 225;
    static final double CARD_HEIGHT = 90;
    /** Gap between the person and their siblings. */
    static final double SIBLING_GAP = 60;
    static final double PARTNER_GAP = 40;
    static final double PARENT_GAP = 40;
    static final double CHILD_GAP = 20;
    /** Gap between the children of different partnerships. */
    static final double GROUP_GAP = 40;
    /** Vertical gap between the rows. */
    static final double ROW_GAP = 60;
    /** Length of the dashed extension for hidden siblings. */
    static final double MORE_STUB = 30;

    /** Relationship of a card to the person in the middle. */
    enum Role {
        CENTER, FATHER, MOTHER, GRANDPARENT, PARENT_IN_LAW, OLDER_SIBLING, YOUNGER_SIBLING,
        PARTNER, SPOUSE, EX_PARTNER, EX_SPOUSE, CHILD, GRANDCHILD
    }

    /**
     * A person card at x/y (top left).
     *
     * @param focus belongs to the area that should be fully visible when zooming automatically
     *              (person, parents, children)
     */
    record Card(Person person, Role role, double x, double y, boolean focus) {
    }

    /** A connecting line; dashed towards hidden siblings and towards missing parents. */
    record Connector(double x1, double y1, double x2, double y2, boolean dashed) {
    }

    /**
     * A dashed card for a parent or grandparent who is not recorded.
     *
     * @param role {@link Role#FATHER}, {@link Role#MOTHER}, {@link Role#GRANDPARENT} or {@link Role#PARENT_IN_LAW}
     * @param sex   male for a father's slot, female for a mother's slot
     * @param child whose father or mother is missing
     */
    record Placeholder(Role role, Sex sex, Person child, double x, double y) {
    }

    /** Hint "+ N older/younger" below the card at x/y (top left of that card). */
    record More(int count, boolean older, double cardX, double cardY) {
    }

    private final List<Card> cards = new ArrayList<>();
    private final List<Connector> lines = new ArrayList<>();
    private final List<More> more = new ArrayList<>();
    private final List<Placeholder> placeholders = new ArrayList<>();
    private double minX;
    private double maxX;
    private double maxY;
    private double focusMinX = Double.MAX_VALUE;
    private double focusMaxX = -Double.MAX_VALUE;
    private double focusMinY = Double.MAX_VALUE;
    private double focusMaxY = -Double.MAX_VALUE;
    /** Left and right edge of the person's own parents in the parents' row. */
    private double parentsLeft;
    private double parentsRight;

    private FamilyTreeLayout() {
    }

    static FamilyTreeLayout of(Person person) {
        FamilyTreeLayout layout = new FamilyTreeLayout();
        layout.build(person);
        return layout;
    }

    /** In drawing order. */
    List<Card> cards() {
        return cards;
    }

    List<Connector> lines() {
        return lines;
    }

    List<More> more() {
        return more;
    }

    List<Placeholder> placeholders() {
        return placeholders;
    }

    double minX() {
        return minX;
    }

    double maxX() {
        return maxX;
    }

    double maxY() {
        return maxY;
    }

    /** Area of the focus cards: {minX, maxX, minY, maxY}. */
    double[] focusBounds() {
        return new double[] {focusMinX, focusMaxX, focusMinY, focusMaxY};
    }

    private void build(Person person) {
        FamilyCircle circle = FamilyCircle.of(person);
        // grandparent row only above a recorded parent (who then always shows two slots)
        double parentTop = circle.hasParents() ? CARD_HEIGHT + ROW_GAP : 0;
        double centerTop = parentTop + CARD_HEIGHT + ROW_GAP;

        // without siblings (no parents' family) the line goes down to the person
        parents(circle, parentTop, circle.hasParents() ? centerTop - ROW_GAP / 2 : centerTop);
        card(person, Role.CENTER, -CARD_WIDTH / 2, centerTop, true);
        List<Anchor> anchors = new ArrayList<>();
        List<PartnerSpot> partners = new ArrayList<>();
        double[] edges = partners(circle, centerTop, anchors, partners);
        parentsInLaw(partners, parentTop);
        if (circle.hasParents()) {
            siblings(circle, edges[0], edges[1], centerTop);
        }
        children(anchors, centerTop + CARD_HEIGHT);
    }

    /**
     * Father and mother (or their placeholders) and above each recorded parent their two parents; the line ends at
     * {@code lineEndY} (above the sibling row, or at the person if there are no siblings).
     */
    private void parents(FamilyCircle circle, double top, double lineEndY) {
        double width = CARD_WIDTH;
        // grandparent couples must not overlap
        double fatherRow = circle.father() == null ? 0 : rowWidth(2, CARD_WIDTH, CHILD_GAP);
        double motherRow = circle.mother() == null ? 0 : rowWidth(2, CARD_WIDTH, CHILD_GAP);
        double distance = Math.max(width + PARENT_GAP, fatherRow / 2 + motherRow / 2 + GROUP_GAP);
        double fatherX = -distance / 2;
        double motherX = distance / 2;
        parentsLeft = fatherX - width / 2;
        parentsRight = motherX + width / 2;
        slot(circle.father(), Role.FATHER, Sex.MALE, circle.person(), fatherX - width / 2, top, true);
        slot(circle.mother(), Role.MOTHER, Sex.FEMALE, circle.person(), motherX - width / 2, top, true);
        if (circle.father() != null) {
            grandparents(circle.father(), fatherX, top);
        }
        if (circle.mother() != null) {
            grandparents(circle.mother(), motherX, top);
        }
        double lineY = top + CARD_HEIGHT / 2;
        line(fatherX + width / 2, lineY, motherX - width / 2, lineY, circle.father() == null || circle.mother() == null);
        line(0, lineY, 0, lineEndY, !circle.hasParents());
    }

    /** The two parents of {@code parent} (or their placeholders), centred above the parent at {@code parentX}. */
    private void grandparents(Person parent, double parentX, double parentTop) {
        double width = CARD_WIDTH;
        double x = parentX - rowWidth(2, width, CHILD_GAP) / 2;
        FamilyCircle parents = FamilyCircle.of(parent);
        slot(parents.father(), Role.GRANDPARENT, Sex.MALE, parent, x, 0, false);
        slot(parents.mother(), Role.GRANDPARENT, Sex.FEMALE, parent, x + width + CHILD_GAP, 0, false);
        boolean noFather = parents.father() == null;
        boolean noMother = parents.mother() == null;
        double lineY = CARD_HEIGHT / 2;
        line(parentX - CHILD_GAP / 2, lineY, parentX + CHILD_GAP / 2, lineY, noFather || noMother);
        line(parentX, lineY, parentX, parentTop, noFather && noMother);
    }

    /** A partner card in the person's row: the partner and the x of the card's centre. */
    private record PartnerSpot(Person partner, double centerX) {
    }

    /**
     * The parents of each partner in the parents' row, as close as possible above the partner but outside the
     * person's own parents (and outside the pairs placed before). A pair that does not sit straight above its
     * partner is connected by a line with a bend just below the row.
     */
    private void parentsInLaw(List<PartnerSpot> partners, double top) {
        double pairWidth = rowWidth(2, CARD_WIDTH, CHILD_GAP);
        double rightEnd = parentsRight;
        int index = 0;
        for (PartnerSpot spot : partners.stream().filter(p -> p.centerX() > 0)
                .sorted(Comparator.comparingDouble(PartnerSpot::centerX)).toList()) {
            double x = Math.max(spot.centerX() - pairWidth / 2, rightEnd + GROUP_GAP);
            parentsOfPartner(spot, x, top, index++);
            rightEnd = x + pairWidth;
        }
        double leftEnd = parentsLeft;
        for (PartnerSpot spot : partners.stream().filter(p -> p.centerX() < 0)
                .sorted(Comparator.comparingDouble(PartnerSpot::centerX).reversed()).toList()) {
            double x = Math.min(spot.centerX() + pairWidth / 2, leftEnd - GROUP_GAP) - pairWidth;
            parentsOfPartner(spot, x, top, index++);
            leftEnd = x;
        }
    }

    /** Father and mother of a partner (or their placeholders) from {@code x} on, with the line down to the partner. */
    private void parentsOfPartner(PartnerSpot spot, double x, double top, int index) {
        double width = CARD_WIDTH;
        FamilyCircle parents = FamilyCircle.of(spot.partner());
        slot(parents.father(), Role.PARENT_IN_LAW, Sex.MALE, spot.partner(), x, top, false);
        slot(parents.mother(), Role.PARENT_IN_LAW, Sex.FEMALE, spot.partner(), x + width + CHILD_GAP, top, false);
        boolean noFather = parents.father() == null;
        boolean noMother = parents.mother() == null;
        boolean dashed = noFather && noMother;
        double pairCenter = x + width + CHILD_GAP / 2;
        double lineY = top + CARD_HEIGHT / 2;
        double partnerTop = top + CARD_HEIGHT + ROW_GAP;
        line(pairCenter - CHILD_GAP / 2, lineY, pairCenter + CHILD_GAP / 2, lineY, noFather || noMother);
        if (Math.abs(pairCenter - spot.centerX()) < 0.5) {
            line(pairCenter, lineY, pairCenter, partnerTop, dashed);
            return;
        }
        // bends above the sibling line; several pairs slightly offset so their lines do not touch
        double bendY = top + CARD_HEIGHT + 10 + Math.min(index, 3) * 5;
        line(pairCenter, lineY, pairCenter, bendY, dashed);
        line(pairCenter, bendY, spot.centerX(), bendY, dashed);
        line(spot.centerX(), bendY, spot.centerX(), partnerTop, dashed);
    }

    /** The card of a recorded (grand)parent, or a dashed placeholder if {@code person} is {@code null}. */
    private void slot(Person person, Role role, Sex sex, Person child, double x, double y, boolean focus) {
        if (person != null) {
            card(person, role, x, y, focus);
            return;
        }
        placeholders.add(new Placeholder(role, sex, child, x, y));
        area(x, y, focus);
    }

    /** Attachment point of the line to a group of children. */
    private record Anchor(double x, double y, List<Person> children) {
    }

    /**
     * Partners next to the person: the first on the right, the second on the left, further
     * ones alternating further out. The children hang from the line between person and
     * partner, children without a known partner directly below the person.
     *
     * @param spots receives each partner card (for the parents-in-law)
     * @return left and right edge of the row (for the siblings)
     */
    private double[] partners(FamilyCircle circle, double top, List<Anchor> anchors, List<PartnerSpot> spots) {
        double left = -CARD_WIDTH / 2;
        double right = CARD_WIDTH / 2;
        double width = CARD_WIDTH;
        int index = 0;
        for (FamilyCircle.Partnership partnership : circle.partnerships()) {
            Person partner = partnership.partner();
            if (partner == null) {
                if (!partnership.children().isEmpty()) {
                    anchors.add(new Anchor(0, top + CARD_HEIGHT, partnership.children()));
                }
                continue;
            }
            boolean onRight = index % 2 == 0;
            // partners further out: line slightly lower, so it stays distinguishable
            double lineY = top + CARD_HEIGHT / 2 + (index / 2) * 14;
            Role role = partnership.married()
                    ? (partnership.divorced() ? Role.EX_SPOUSE : Role.SPOUSE)
                    : (partnership.divorced() ? Role.EX_PARTNER : Role.PARTNER);
            double anchorX;
            if (onRight) {
                double x = right + PARTNER_GAP;
                card(partner, role, x, top, false);
                spots.add(new PartnerSpot(partner, x + width / 2));
                line(CARD_WIDTH / 2, lineY, x, lineY);
                anchorX = x - PARTNER_GAP / 2;
                right = x + width;
            } else {
                double x = left - PARTNER_GAP - width;
                card(partner, role, x, top, false);
                spots.add(new PartnerSpot(partner, x + width / 2));
                line(x + width, lineY, -CARD_WIDTH / 2, lineY);
                anchorX = x + width + PARTNER_GAP / 2;
                left = x;
            }
            if (!partnership.children().isEmpty()) {
                anchors.add(new Anchor(anchorX, lineY, partnership.children()));
            }
            index++;
        }
        return new double[] {left, right};
    }

    /** Next older sibling on the left, next younger on the right, on a line below the parents. */
    private void siblings(FamilyCircle circle, double left, double right, double top) {
        double width = CARD_WIDTH;
        double barY = top - ROW_GAP / 2;
        double barLeft = 0;
        double barRight = 0;
        if (circle.olderSibling() != null) {
            double x = left - SIBLING_GAP - width;
            card(circle.olderSibling(), Role.OLDER_SIBLING, x, top, false);
            barLeft = x + width / 2;
            line(barLeft, barY, barLeft, top);
            if (circle.moreOlder() > 0) {
                more(barLeft, barY, -1, circle.moreOlder(), true, x, top);
            }
        }
        if (circle.youngerSibling() != null) {
            double x = right + SIBLING_GAP;
            card(circle.youngerSibling(), Role.YOUNGER_SIBLING, x, top, false);
            barRight = x + width / 2;
            line(barRight, barY, barRight, top);
            if (circle.moreYounger() > 0) {
                more(barRight, barY, 1, circle.moreYounger(), false, x, top);
            }
        }
        line(barLeft, barY, barRight, barY);
        line(0, barY, 0, top);
    }

    /**
     * Children per partnership, as close as possible below their attachment point, laid out
     * from left to right without overlap; below each child their children.
     */
    private void children(List<Anchor> anchors, double rowBottom) {
        if (anchors.isEmpty()) {
            return;
        }
        double top = rowBottom + ROW_GAP;
        double width = CARD_WIDTH;
        List<Anchor> sorted = anchors.stream().sorted(Comparator.comparingDouble(Anchor::x)).toList();
        double previousEnd = Double.NEGATIVE_INFINITY;
        for (int group = 0; group < sorted.size(); group++) {
            Anchor anchor = sorted.get(group);
            List<Double> columns = anchor.children().stream()
                    .map(child -> Math.max(width,
                            rowWidth(FamilyCircle.grandchildren(child).size(), CARD_WIDTH, CHILD_GAP)))
                    .toList();
            double groupWidth = columns.stream().mapToDouble(Double::doubleValue).sum()
                    + (columns.size() - 1) * CHILD_GAP;
            double x = Math.max(anchor.x() - groupWidth / 2, previousEnd + GROUP_GAP);
            previousEnd = x + groupWidth;

            // cross lines of different groups slightly offset, so they do not touch
            double barY = rowBottom + ROW_GAP / 2 - 8 + Math.min(group, 3) * 6;
            double first = Double.NaN;
            double last = Double.NaN;
            for (int i = 0; i < columns.size(); i++) {
                Person child = anchor.children().get(i);
                double childCenter = x + columns.get(i) / 2;
                card(child, Role.CHILD, childCenter - width / 2, top, true);
                line(childCenter, barY, childCenter, top);
                grandchildren(child, childCenter, top + CARD_HEIGHT);
                first = Double.isNaN(first) ? childCenter : first;
                last = childCenter;
                x += columns.get(i) + CHILD_GAP;
            }
            line(anchor.x(), anchor.y(), anchor.x(), barY);
            line(Math.min(anchor.x(), first), barY, Math.max(anchor.x(), last), barY);
        }
    }

    /** Grandchildren below the child with the centre {@code childX}. */
    private void grandchildren(Person child, double childX, double childBottom) {
        List<Person> grandchildren = FamilyCircle.grandchildren(child);
        if (grandchildren.isEmpty()) {
            return;
        }
        double width = CARD_WIDTH;
        double top = childBottom + ROW_GAP;
        double barY = childBottom + ROW_GAP / 2;
        double rowWidth = rowWidth(grandchildren.size(), width, CHILD_GAP);
        double x = childX - rowWidth / 2;
        line(childX, childBottom, childX, barY);
        line(x + width / 2, barY, x + rowWidth - width / 2, barY);
        for (Person grandchild : grandchildren) {
            card(grandchild, Role.GRANDCHILD, x, top, false);
            line(x + width / 2, barY, x + width / 2, top);
            x += width + CHILD_GAP;
        }
    }

    static double rowWidth(int count, double width, double gap) {
        return count == 0 ? 0 : count * width + (count - 1) * gap;
    }

    /**
     * Further siblings that are not shown: a dashed extension of the sibling line outwards and a
     * hint below the card.
     *
     * @param direction -1 to the left, 1 to the right
     */
    private void more(double fromX, double barY, int direction, int count, boolean older, double cardX, double cardTop) {
        double toX = fromX + direction * (CARD_WIDTH / 2 + MORE_STUB);
        lines.add(new Connector(fromX, barY, toX, barY, true));
        more.add(new More(count, older, cardX, cardTop));
        extend(Math.min(fromX, toX), Math.max(fromX, toX), cardTop + CARD_HEIGHT + 24);
    }

    private void line(double x1, double y1, double x2, double y2) {
        line(x1, y1, x2, y2, false);
    }

    private void line(double x1, double y1, double x2, double y2, boolean dashed) {
        lines.add(new Connector(x1, y1, x2, y2, dashed));
    }

    private void card(Person person, Role role, double x, double y, boolean focus) {
        cards.add(new Card(person, role, x, y, focus));
        area(x, y, focus);
    }

    /** Takes a card at x/y into the drawing area and, with {@code focus}, into the focus area. */
    private void area(double x, double y, boolean focus) {
        extend(x, x + CARD_WIDTH, y + CARD_HEIGHT);
        if (focus) {
            focusMinX = Math.min(focusMinX, x);
            focusMaxX = Math.max(focusMaxX, x + CARD_WIDTH);
            focusMinY = Math.min(focusMinY, y);
            focusMaxY = Math.max(focusMaxY, y + CARD_HEIGHT);
        }
    }

    private void extend(double left, double right, double bottom) {
        minX = Math.min(minX, left);
        maxX = Math.max(maxX, right);
        maxY = Math.max(maxY, bottom);
    }
}
