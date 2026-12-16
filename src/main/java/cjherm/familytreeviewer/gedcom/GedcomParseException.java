package cjherm.familytreeviewer.gedcom;

import cjherm.familytreeviewer.problem.Problem;

import java.util.List;

/**
 * A GEDCOM file that cannot be read. Like {@code ProblemException} it names a {@link Problem}; the UI
 * builds the text for the user. The message is only the problem's name (no line content in logs).
 */
public class GedcomParseException extends Exception {

    private static final long serialVersionUID = 1L;

    private final Problem problem;
    private final transient List<Object> args;

    public GedcomParseException(Problem problem, Object... args) {
        super(problem.name());
        this.problem = problem;
        this.args = List.of(args);
    }

    public Problem problem() {
        return problem;
    }

    /** The arguments for the text, in the order {@link Problem} documents. */
    public Object[] args() {
        return args.toArray();
    }
}
