package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.Activity;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.GedcomDate;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Sex;
import cjherm.familytreeviewer.texts.Texts;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A short text about a person's life made from the recorded data, e.g. "Born in autumn 1950 as the first child of
 * X and Y. Together with B welcomed two children named C and D." Only happy facts (user's wish): no death, no divorce, and divorced
 * partners are not named. What is not recorded is left out.
 * <p>
 * The sentences are in the texts ({@code story.*}), one wording per line; a person always gets the same ones.
 * {@code [a|b|c]} in a wording stands for male, female and unknown sex.
 */
public final class LifeText {

    static final int MAX_SENTENCES = 5;
    /** More children (or siblings, …) than this are only counted. */
    private static final int MAX_NAMES = 6;
    private static final int MAX_OCCUPATIONS = 3;

    /** The possible sentences in the order of a life; {@code priority}: 0 is the last one to be left out. */
    private enum Topic {
        BIRTH(0), BAPTISM(7), SIBLINGS(6), EDUCATION(4), OCCUPATION(3), PARTNERS(2), CHILDREN(1), GRANDCHILDREN(5);

        private final int priority;

        Topic(int priority) {
            this.priority = priority;
        }
    }

    private static final Pattern BY_SEX = Pattern.compile("\\[([^|\\]]*)\\|([^|\\]]*)\\|([^|\\]]*)]");
    private static final Pattern PLAIN_DATE =
            Pattern.compile("(?:(?:\\d{1,2} )?(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC) )?(\\d{3,4})");
    private static final Pattern YEAR = Pattern.compile("\\b(\\d{3,4})\\b");
    private static final List<String> MONTHS_FROM_SPRING =
            List.of("MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC", "JAN", "FEB");

    // Words in the data, not in the UI: a chronicle may be written in any language, whatever the UI uses.
    private static final Pattern UNHAPPY = words("arbeitslos|unemploy|bezrobot|abgebroch|dropped out|przerwan"
            + "|häftling|prisoner|więzie|gefangen|invalid|inwalid");
    private static final Pattern NURSERY = words("kindergarten|kita|nursery|przedszkole");
    private static final Pattern DOCTORATE = words("promotion|doctorate|doktorat|phd");
    private static final Pattern STUDY =
            words("studium|studies|university|universit|uniwersytet|college|hochschule|studia|politechnika");
    private static final Pattern TRAINING = words("ausbildung|apprenticeship|lehre$|nauka zawodu");
    private static final Pattern PRIMARY = words("grundschule|primary school|elementary school|podstawowa");
    private static final Pattern SCHOOL =
            words("schule|school|gymnasium|gimnazjum|liceum|technikum|szkoła|abitur|matura");
    /** "Studium der Medizin", "University: Medicine", "Studium (Medizin)" → the subject. */
    private static final Pattern SUBJECT = Pattern.compile(
            "^(?:studium|studies|university|college|studia|promotion|doctorate|doktorat|ausbildung|apprenticeship)"
                    + "\\s*(?:[:(–,-]\\s*|(?:der|of)\\s+|\\s)(.+?)\\)?$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /** A rest like "an der …" or "des …" is no subject. */
    private static final Pattern NO_SUBJECT =
            Pattern.compile("^(?:an|am|at|des|im|in|bei|w|we|na|the)\\s.*", Pattern.CASE_INSENSITIVE);

    /** Kinds of education, the most interesting last. */
    private enum Education { PRIMARY, OTHER, SCHOOL, TRAINING, STUDY, DOCTORATE }

    private final Person person;

    private LifeText(Person person) {
        this.person = person;
    }

    /** At most {@value #MAX_SENTENCES} sentences in the UI language; empty if too little is recorded. */
    public static String of(Person person) {
        return new LifeText(person).text();
    }

    /** The text to show: the one written by the user, otherwise the one made from the data ({@link #of}). */
    public static String shown(Person person) {
        return person.getLifeText() != null ? person.getLifeText() : of(person);
    }

    private String text() {
        Map<Topic, String> sentences = new EnumMap<>(Topic.class);
        for (Topic topic : Topic.values()) {
            String sentence = switch (topic) {
                case BIRTH -> birth();
                case BAPTISM -> baptism();
                case SIBLINGS -> siblings();
                case EDUCATION -> education();
                case OCCUPATION -> occupation();
                case PARTNERS -> partners();
                case CHILDREN -> children();
                case GRANDCHILDREN -> grandchildren();
            };
            if (sentence != null) {
                sentences.put(topic, sentence.replaceFirst("\\.\\.$", ".")); // a name such as "Karl Müller jr."
            }
        }
        return sentences.keySet().stream()
                .sorted((a, b) -> a.priority - b.priority).limit(MAX_SENTENCES)
                .sorted().map(sentences::get).collect(Collectors.joining(" "));
    }

    // --- The sentences -----------------------------------------------------

    private String birth() {
        String when = when(person.getBirth());
        String where = where(person.getBirth());
        String parents = parents();
        return when.isEmpty() && where.isEmpty() && parents.isEmpty() ? null
                : sentence("story.birth", when, where, parents);
    }

    /** "as the first child of X and Y"; the position only if the birth dates of all siblings leave no doubt. */
    private String parents() {
        if (person.getParentFamilies().isEmpty()) {
            return "";
        }
        Family family = person.getParentFamilies().get(0);
        List<Person> parents = new ArrayList<>();
        for (Person parent : new Person[] {family.getHusband(), family.getWife()}) {
            if (parent != null && isNamed(parent)) {
                parents.add(parent);
            }
        }
        if (parents.isEmpty()) {
            return "";
        }
        String names = PersonFormat.couple(parents);
        List<String> ordinals = list("story.ordinals");
        int position = position(family);
        return piece(position < 0 || position >= ordinals.size() ? Texts.count("story.childOf", parents.size(), names)
                : Texts.count("story.nthChildOf", parents.size(), names, ordinals.get(position)));
    }

    private int position(Family family) {
        List<Person> children = family.getChildrenInBirthOrder();
        if (children.size() < 2) {
            return -1;
        }
        for (int i = 0; i < children.size(); i++) {
            if (plainDate(children.get(i).getBirth()) == null
                    || i > 0 && !isClearlyBefore(children.get(i - 1), children.get(i))) {
                return -1;
            }
        }
        return children.indexOf(person);
    }

    /** Whether the first was born before the second; not clear for "1950" and "May 1950", nor for twins. */
    private static boolean isClearlyBefore(Person first, Person second) {
        int a = GedcomDate.sortKey(first.getBirth().date());
        int b = GedcomDate.sortKey(second.getBirth().date());
        for (int unit : new int[] {10000, 100, 1}) {
            int x = a / unit;
            int y = b / unit;
            if (unit < 10000 && (x % 100 == 0 || y % 100 == 0)) {
                return false;
            }
            if (x != y) {
                return x < y;
            }
        }
        return false;
    }

    private String baptism() {
        Event baptism = person.getBaptism();
        String when = when(baptism);
        String where = where(baptism);
        return when.isEmpty() && where.isEmpty() ? null : sentence("story.baptism", when, where);
    }

    private String siblings() {
        List<Person> siblings = person.getSiblings();
        String names = names(siblings);
        return names.isEmpty() ? null : sentence("story.siblings", number(siblings.size() + 1), names);
    }

    private String education() {
        String best = null;
        Education bestKind = null;
        for (Activity entry : person.getEducation()) {
            Education kind = kind(entry);
            if (kind == null || bestKind != null && kind.compareTo(bestKind) < 0) {
                continue;
            }
            String sentence = education(entry, kind);
            if (sentence != null) { // of the same kind the later one
                best = sentence;
                bestKind = kind;
            }
        }
        return best;
    }

    private static Education kind(Activity entry) {
        String name = text(entry.name());
        String agency = text(entry.agency());
        if (UNHAPPY.matcher(name + " " + agency).find() || NURSERY.matcher(name).find()) {
            return null;
        }
        if (DOCTORATE.matcher(name).find()) {
            return Education.DOCTORATE;
        }
        if (STUDY.matcher(name).find()) {
            return Education.STUDY;
        }
        if (TRAINING.matcher(name).find()) {
            return Education.TRAINING;
        }
        if (PRIMARY.matcher(name).find()) {
            return Education.PRIMARY;
        }
        if (SCHOOL.matcher(name).find()) {
            return Education.SCHOOL;
        }
        if (STUDY.matcher(agency).find()) {
            return Education.STUDY; // "Medicine" at a university
        }
        return name.isEmpty() ? Education.SCHOOL : Education.OTHER;
    }

    private String education(Activity entry, Education kind) {
        String name = text(entry.name());
        String agency = text(entry.agency());
        String place = city(entry.place());
        String at = agency.isEmpty() ? "" : piece(at(agency));
        if (!place.isEmpty() && !agency.contains(place)) {
            at += piece(Texts.get("story.in", place));
        }
        String subject = "";
        Matcher matcher = SUBJECT.matcher(name);
        if (matcher.matches()) {
            subject = NO_SUBJECT.matcher(matcher.group(1)).matches() ? "" : matcher.group(1);
        } else if (!STUDY.matcher(name).find()) {
            subject = name;
        }
        return switch (kind) {
            case STUDY -> subject.isEmpty() && at.isEmpty() ? null : sentence("story.study",
                    subject.isEmpty() ? "" : piece(Texts.get("story.subject", subject)), at);
            case DOCTORATE -> sentence("story.doctorate", inBrackets(matcher.matches() ? subject : ""), at);
            case TRAINING -> sentence("story.training", trainedAs(matcher.matches() ? subject : ""), at);
            case SCHOOL, PRIMARY -> at.isEmpty() ? null : sentence("story.school", at);
            case OTHER -> sentence("story.otherEducation", name, at);
        };
    }

    /** " as a cook" if the words are of the UI language, otherwise " (cook)". */
    private static String trainedAs(String text) {
        String[] parts = text.split("\\s+", 2);
        return parts.length == 2 && list("story.trainedAs").contains(parts[0]) ? " " + text
                : inBrackets(text.replaceFirst("^(zum|zur|als|as|na)\\s+", ""));
    }

    /** "at the University of X": the article depends on the first word, see {@code story.at}. */
    private static String at(String agency) {
        String first = agency.split("\\s+")[0].toLowerCase(Locale.ROOT);
        for (String rule : Texts.get("story.at").split("\n")) {
            int colon = rule.lastIndexOf(':');
            for (String word : colon < 0 ? new String[0] : rule.substring(colon + 1).trim().split(",")) {
                // short ones such as "uni" only as a whole word, "schule" also in "Hochschule"
                if (word.equals("*") || first.equals(word) || word.length() > 4 && first.endsWith(word)) {
                    return rule.substring(0, colon).trim().replace("{rest}", agency.substring(first.length()).trim())
                            .replace("{0}", agency);
                }
            }
        }
        return "(" + agency + ")";
    }

    private String occupation() {
        List<Activity> entries = person.getOccupations().stream()
                .filter(a -> !text(a.name()).isEmpty() && !UNHAPPY.matcher(a.name()).find()).toList();
        List<String> names = entries.stream().map(a -> text(a.name())).distinct().limit(MAX_OCCUPATIONS).toList();
        if (names.isEmpty()) {
            return null;
        }
        String employer = entries.size() == 1 ? text(entries.get(0).agency()) : "";
        return sentence("story.occupation", join(names),
                employer.isEmpty() ? "" : piece(Texts.get("story.employer", employer)));
    }

    /** Partnerships with a named partner that did not end in a divorce. */
    private List<Family> happyPartnerships() {
        return person.getSpouseFamilies().stream().filter(f -> !f.isDivorced())
                .filter(f -> f.getPartnerOf(person) != null && isNamed(f.getPartnerOf(person))).toList();
    }

    private List<Family> marriages() {
        return happyPartnerships().stream().filter(f -> f.getMarriage() != null).toList();
    }

    private String partners() {
        List<Family> marriages = marriages();
        if (marriages.size() == 1) {
            Family family = marriages.get(0);
            return sentence("story.married", when(family.getMarriage()), where(family.getMarriage()),
                    PersonFormat.fullName(family.getPartnerOf(person)));
        }
        if (marriages.size() > 1) {
            return sentence("story.marriedSeveral", join(marriages.stream().map(f -> {
                String partner = PersonFormat.fullName(f.getPartnerOf(person));
                String when = when(f.getMarriage()).trim();
                return when.isEmpty() ? partner : Texts.get("story.marriedWhen", partner, when);
            }).toList()));
        }
        List<Family> partnerships = happyPartnerships();
        return partnerships.isEmpty() || otherParent() != null ? null // named in the sentence about the children
                : sentence("story.partners",
                        join(partnerships.stream().map(f -> PersonFormat.fullName(f.getPartnerOf(person))).toList()));
    }

    /** The partner with whom the person has all their children, or {@code null}. */
    private Person otherParent() {
        List<Person> all = person.getChildren();
        List<Family> withChildren = happyPartnerships().stream().filter(f -> !f.getChildren().isEmpty()).toList();
        return withChildren.size() == 1 && happyPartnerships().size() == 1
                && withChildren.get(0).getChildren().size() == all.size()
                ? withChildren.get(0).getPartnerOf(person) : null;
    }

    private String children() {
        List<Person> children = byBirth(person.getChildren());
        if (children.isEmpty()) {
            return null;
        }
        String count = count("story.children", children.size());
        String names = named(children);
        Person other = otherParent();
        if (other == null) {
            return sentence("story.childrenOf", count, names);
        }
        return marriages().isEmpty()
                ? sentence("story.childrenWith", count, names, PersonFormat.fullName(other))
                : sentence("story.childrenOfCouple", count, names); // follows the sentence about the marriage
    }

    private String grandchildren() {
        List<Person> all = byBirth(person.getChildren().stream()
                .flatMap(c -> c.getChildren().stream()).distinct().toList());
        return all.isEmpty() ? null
                : sentence("story.grandchildrenOf", count("story.grandchildren", all.size()), named(all));
    }

    // --- Building blocks ---------------------------------------------------

    /**
     * One of the wordings of {@code key}, always the same one for a person. Optional parts start with their own
     * space, so nothing is left when they are empty.
     */
    private String sentence(String key, Object... args) {
        String[] wordings = Texts.get(key).split("\n");
        String wording = wordings[Math.floorMod((key + person.getId()).hashCode(), wordings.length)].trim();
        int group = person.getSex() == Sex.MALE ? 1 : person.getSex() == Sex.FEMALE ? 2 : 3;
        // before the names are filled in, as those may contain brackets
        wording = BY_SEX.matcher(wording).replaceAll(m -> Matcher.quoteReplacement(m.group(group)));
        for (int i = 0; i < args.length; i++) {
            wording = wording.replace("{" + i + "}", args[i].toString());
        }
        return wording;
    }

    /** "in autumn 1950", "in 1950", "around 1950", "before 1950", … with a leading space, or empty. */
    private static String when(Event event) {
        String date = event == null || event.date() == null ? ""
                : event.date().trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        Matcher plain = PLAIN_DATE.matcher(date);
        if (plain.matches()) {
            boolean southern = event.hasCoordinates() && event.latitude() < 0; // spring is autumn there
            int month = southern ? -1 : MONTHS_FROM_SPRING.indexOf(text(plain.group(1)));
            String[] seasons = Texts.get("story.seasons").split("\n");
            return piece(month < 0 || seasons.length != 4 ? Texts.get("story.year", plain.group(2))
                    : seasons[month / 3].trim().replace("{0}", plain.group(2)));
        }
        if (date.matches("(ABT|CAL|EST) .*")) {
            Matcher year = YEAR.matcher(date);
            return year.find() ? piece(Texts.get("story.around", year.group(1))) : "";
        }
        return date.matches("(BEF|AFT) .*\\d{3,4}|BET .*\\d{3,4} AND .*\\d{3,4}")
                ? piece(GedcomDateFormatter.format(date)) : "";
    }

    private static String plainDate(Event event) {
        String date = event == null || event.date() == null ? ""
                : event.date().trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        return PLAIN_DATE.matcher(date).matches() ? date : null;
    }

    private static String where(Event event) {
        String city = event == null ? "" : city(event.place());
        return city.isEmpty() ? "" : piece(Texts.get("story.in", city));
    }

    /** The first part of "Stuttgart, Baden-Württemberg, Germany". */
    private static String city(String place) {
        for (String part : text(place).split(",")) {
            if (!part.isBlank()) {
                return part.trim();
            }
        }
        return "";
    }

    /** First names in a row; empty if there are too many or one is not known. */
    private static String names(List<Person> persons) {
        return persons.isEmpty() || persons.size() > MAX_NAMES || !persons.stream().allMatch(LifeText::isNamed) ? ""
                : join(persons.stream().map(PersonFormat::firstName).toList());
    }

    private static boolean isNamed(Person person) {
        return person.getFullName().codePoints().anyMatch(Character::isLetter);
    }

    private static List<Person> byBirth(List<Person> persons) {
        return persons.stream().sorted(Comparator.comparing(
                p -> p.getBirth() == null ? null : GedcomDate.sortKey(p.getBirth().date()),
                Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** "A, B and C". */
    private static String join(List<String> parts) {
        int last = parts.size() - 1;
        return last == 0 ? parts.get(0)
                : Texts.get("onThisDay.couple", String.join(", ", parts.subList(0, last)), parts.get(last));
    }

    /** "two children". */
    private static String count(String key, int n) {
        return Texts.count(key, n, number(n));
    }

    /** "two", from a certain number on "13". */
    private static String number(int n) {
        List<String> words = list("story.numbers");
        return n <= words.size() ? words.get(n - 1) : String.valueOf(n);
    }

    private static List<String> list(String key) {
        return List.of(Texts.get(key).split(","));
    }

    /** A part of a sentence with the space before it (not before a comma). */
    private static String piece(String text) {
        return text.isEmpty() || text.startsWith(",") ? text : " " + text;
    }

    private static String inBrackets(String text) {
        return text.isEmpty() ? "" : " (" + text + ")";
    }

    /** " named Karl and Eva"; empty if the names are left out. */
    private static String named(List<Person> persons) {
        String names = names(persons);
        return names.isEmpty() ? "" : piece(Texts.count("story.named", persons.size(), names));
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static Pattern words(String alternatives) {
        return Pattern.compile(alternatives, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }
}
