package cjherm.familytreeviewer;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.model.FamilyTree;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The sample family of the tests ({@code src/test/resources/familie-mueller.ged}): eleven persons of the Müller
 * family in four families. Every test that needs it gets it from here, loaded fresh, so tests can't influence
 * each other.
 */
public final class TestData {

    /** The sample GEDCOM file; never change it in a test, use {@link #copySample(Path)}. */
    public static final Path SAMPLE = Path.of("src/test/resources/familie-mueller.ged");

    private TestData() {
    }

    /** The sample file loaded as a family tree (a new one at every call). */
    public static FamilyTree sampleTree() {
        try {
            return FamilyTree.load(SAMPLE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GedcomParseException e) {
            throw new IllegalStateException("The sample file can't be read", e);
        }
    }

    /** The GEDCOM records of the sample file. */
    public static List<GedcomNode> sampleRecords() {
        try {
            return new GedcomParser().parse(SAMPLE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GedcomParseException e) {
            throw new IllegalStateException("The sample file can't be read", e);
        }
    }

    /**
     * Copies the sample file to {@code target} (usually in a {@code @TempDir}), for tests that open or change files.
     *
     * @return {@code target}
     */
    public static Path copySample(Path target) throws IOException {
        return Files.copy(SAMPLE, target);
    }
}
