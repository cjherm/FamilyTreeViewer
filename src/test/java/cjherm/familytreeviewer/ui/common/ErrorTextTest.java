package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorTextTest {

    @Test
    void everyProblemHasAText() {
        for (Problem problem : Problem.values()) {
            String text = ErrorText.of(problem, "A", "B");
            assertFalse(text.isBlank(), problem.name());
            assertFalse(text.contains(problem.name()), problem.name());
            // a missing text would be shown as its key, e.g. "chronik.noRoot"
            // (the file name chronik.xml is part of some texts)
            assertFalse(text.replace("chronik.xml", "")
                    .matches(".*\\b(gedcom|nameDays|autosave|chronik|document)\\.[a-z][A-Za-z]+\\b.*"), problem + ": " + text);
        }
    }

    @Test
    void exceptionsAreShownWithTheTextOfTheirProblem() {
        assertEquals(ErrorText.of(Problem.AUTOSAVE_ALREADY_OPEN, "a.chronik"),
                ErrorText.of(new ProblemException(Problem.AUTOSAVE_ALREADY_OPEN, "a.chronik")));
        assertEquals(ErrorText.of(Problem.GEDCOM_INVALID_LINE, 3, "x"),
                ErrorText.of(new GedcomParseException(Problem.GEDCOM_INVALID_LINE, 3, "x")));
    }

    @Test
    void messageForTheLogsContainsNoArguments() {
        ProblemException e = new ProblemException(Problem.GEDCOM_INVALID_LINE, 3, "1 NAME Heinrich /Müller/");
        assertEquals("GEDCOM_INVALID_LINE", e.getMessage());
        assertTrue(ErrorText.of(e).contains("Heinrich"));
    }
}
