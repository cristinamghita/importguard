package importguard.view;

import importguard.model.ColumnMapping;
import importguard.model.Issue;
import importguard.model.Table;

import java.nio.file.Path;
import java.util.List;

/**
 * View in the MVC sense: everything the user sees goes through this interface.
 * The controller decides <em>what</em> to show and when; implementations decide <em>how</em>.
 */
public interface ReportView {

    /** Help requested with -h/--help (standard output). */
    void showHelp();

    /** Wrong number of arguments: usage on the error stream. */
    void showUsageError();

    /** A usage or read error. */
    void showError(String message);

    /** An input or rules file does not exist. */
    void showFileNotFound(String file);

    /** Banner and the file being checked. */
    void showStart(Path file);

    /** How the file was read: format, encoding, size. */
    void showTable(Table table);

    /** The rules in use; {@code null} means automatic (no rules file). */
    void showRules(Path rulesFile);

    /** Auto mode: the detected columns. */
    void showMapping(Table table, ColumnMapping mapping);

    void showSuggestedRulesWritten(Path file);

    void showIssues(List<Issue> issues);

    void showReportWritten(Path file);
}
