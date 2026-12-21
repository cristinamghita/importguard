package importguard.view;

import importguard.model.ColumnMapping;
import importguard.model.Issue;
import importguard.model.Role;
import importguard.model.Table;
import importguard.util.AppInfo;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Plain-text console rendering of a {@link ReportView}. */
public final class ConsoleReportView implements ReportView {

    private final PrintStream out;
    private final PrintStream err;

    public ConsoleReportView(PrintStream out, PrintStream err) {
        this.out = out;
        this.err = err;
    }

    @Override
    public void showHelp() {
        printUsage(out);
    }

    @Override
    public void showUsageError() {
        printUsage(err);
    }

    @Override
    public void showError(String message) {
        err.println("Error: " + message);
    }

    @Override
    public void showFileNotFound(String file) {
        err.println("Error: file not found: " + file);
        err.println("Tip: Windows may hide extensions. Check for names like 'products.rules.txt' (enable File name extensions in Explorer).");
    }

    @Override
    public void showStart(Path file) {
        out.println(AppInfo.NAME + " " + AppInfo.VERSION);
        out.println("File:    " + file);
    }

    @Override
    public void showTable(Table table) {
        out.println("Format:  " + table.details());
        out.println("Rows:    " + table.rows().size() + " data rows, " + table.headers().size() + " columns");
    }

    @Override
    public void showRules(Path rulesFile) {
        out.println("Rules:   " + (rulesFile == null ? "automatic (no rules file)" : rulesFile.toString()));
    }

    @Override
    public void showMapping(Table table, ColumnMapping mapping) {
        out.println();
        out.println("Detected columns");
        List<String[]> lines = new ArrayList<>();
        lines.add(new String[]{"Role", "Column", "Confidence", "Reason"});
        for (Role role : Role.values()) {
            mapping.get(role).ifPresentOrElse(
                    m -> lines.add(new String[]{role.key(), m.header(), Math.round(m.confidence() * 100) + "%", m.reason()}),
                    () -> lines.add(new String[]{role.key(), "-", "-",
                            role.isCore() ? "NOT FOUND, use --map " + role.key() + "=<header>" : "not found (optional)"}));
        }
        TextTable.print(out, lines);
        List<String> unused = new ArrayList<>(table.headers());
        mapping.matches().values().forEach(m -> unused.remove(m.header()));
        if (!unused.isEmpty()) {
            out.println("  Not used: " + String.join(", ", unused));
        }
    }

    @Override
    public void showSuggestedRulesWritten(Path file) {
        out.println();
        out.println("Suggested rules written to " + file);
    }

    @Override
    public void showIssues(List<Issue> issues) {
        out.println();
        if (issues.isEmpty()) {
            out.println("No issues found. The file is clean.");
            return;
        }
        long errors = issues.stream().filter(Issue::isError).count();
        long warnings = issues.size() - errors;
        out.println("Issues");
        List<String[]> lines = new ArrayList<>();
        lines.add(new String[]{"Row", "Column", "Level", "Problem"});
        for (Issue i : issues) {
            lines.add(new String[]{String.valueOf(i.row()), i.column(), i.severity().name(), i.message()});
        }
        TextTable.print(out, lines);
        out.println();
        out.println("Found " + errors + " error" + (errors == 1 ? "" : "s") + " and " + warnings + " warning"
                + (warnings == 1 ? "" : "s") + ".");
    }

    @Override
    public void showReportWritten(Path file) {
        out.println("Report written to " + file);
    }

    private static void printUsage(PrintStream out) {
        out.println(AppInfo.NAME + " " + AppInfo.VERSION + " - catch bad data before it reaches your ERP");
        out.println();
        out.println("Usage:");
        out.println("  java -jar importguard.jar <file>                 auto mode: detect columns, use default rules");
        out.println("  java -jar importguard.jar <file> <rules-file>    rules mode: validate with your rules");
        out.println();
        out.println("Files: .csv .txt .tsv (delimiter , ; tab | auto-detected), .xlsx (first sheet), .json (array of objects)");
        out.println();
        out.println("Options:");
        out.println("  --map role=Header         auto mode: force a column, e.g. --map \"price=Preis netto\"");
        out.println("                            roles: code, name, price, unit, quantity, valid_from");
        out.println("  --suggest-rules <file>    auto mode: write a rules file based on the detected columns");
        out.println("  --report <file.csv>       also write all issues to a CSV report");
        out.println("  -h, --help                show this help");
        out.println();
        out.println("Exit codes: 0 = no errors (warnings allowed), 1 = errors found, 2 = usage or read error");
    }
}
