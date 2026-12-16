package cjherm.familytreeviewer.problem;

import java.io.IOException;
import java.util.List;

/**
 * An {@link IOException} that names a {@link Problem} instead of carrying a text. The message is only
 * the problem's name (it ends up in the logs, which must not contain personal data such as a line
 * of the family tree); the UI builds the text for the user from the problem and its arguments.
 */
public class ProblemException extends IOException {

    private static final long serialVersionUID = 1L;

    private final Problem problem;
    private final transient List<Object> args;

    public ProblemException(Problem problem, Object... args) {
        this(problem, null, args);
    }

    public ProblemException(Problem problem, Throwable cause, Object... args) {
        super(problem.name(), cause);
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
