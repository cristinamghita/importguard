package importguard.view;

import importguard.model.ColumnMapping;
import importguard.model.ColumnMatch;
import importguard.model.Issue;
import importguard.model.Role;
import importguard.model.Table;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleReportViewTest {

    private static final String NL = System.lineSeparator();

    private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
    private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
    private final ConsoleReportView view = new ConsoleReportView(
            new PrintStream(outBytes, true, StandardCharsets.UTF_8), new PrintStream(errBytes, true, StandardCharsets.UTF_8));

    @TempDir
    Path dir;

    private String out() {
        return outBytes.toString(StandardCharsets.UTF_8).replace(NL, "\n");
    }

    private String err() {
        return errBytes.toString(StandardCharsets.UTF_8).replace(NL, "\n");
    }

    private static final Table TABLE = new Table(List.of("Nr", "Text", "Preis", "Extra"),
            List.of(new Table.Row(2, List.of("A", "B", "1"))), true, "CSV", ';', "UTF-8", "CSV, UTF-8, delimiter ';'");

    @Test
    void startTableAndRules() {
        view.showStart(Path.of("p.csv"));
        view.showTable(TABLE);
        view.showRules(null);
        view.showRules(Path.of("p.rules"));
        assertEquals("""
                ImportGuard 0.1.0
                File:    p.csv
                Format:  CSV, UTF-8, delimiter ';'
                Rows:    1 data rows, 4 columns
                Rules:   automatic (no rules file)
                Rules:   p.rules
                """, out());
        assertEquals("", err());
    }

    @Test
    void mappingIsRenderedAsAlignedTable() {
        ColumnMapping mapping = new ColumnMapping(Map.of(
                Role.CODE, new ColumnMatch(Role.CODE, 0, "Nr", 0.95, "header 'Nr'"),
                Role.NAME, new ColumnMatch(Role.NAME, 1, "Text", 0.6, "content"),
                Role.PRICE, new ColumnMatch(Role.PRICE, 2, "Preis", 1.0, "set with --map")));
        view.showMapping(TABLE, mapping);
        assertEquals("""

                Detected columns
                  Role        Column  Confidence  Reason
                  code        Nr      95%         header 'Nr'
                  name        Text    60%         content
                  price       Preis   100%        set with --map
                  unit        -       -           NOT FOUND, use --map unit=<header>
                  quantity    -       -           not found (optional)
                  valid_from  -       -           not found (optional)
                  Not used: Extra
                """, out());
    }

    @Test
    void issuesWithSummaryAndCleanFile() {
        view.showIssues(List.of(new Issue(5, "Preis", "Must be positive ('0')"),
                Issue.warning(12, "-", "Row has 4 values but the header has 3 columns")));
        assertEquals("""

                Issues
                  Row  Column  Level    Problem
                  5    Preis   ERROR    Must be positive ('0')
                  12   -       WARNING  Row has 4 values but the header has 3 columns

                Found 1 error and 1 warning.
                """, out());
        outBytes.reset();
        view.showIssues(List.of());
        assertEquals("\nNo issues found. The file is clean.\n", out());
    }

    @Test
    void errorsGoToTheErrorStream() {
        view.showError("boom");
        view.showFileNotFound("x.csv");
        view.showUsageError();
        String err = err();
        assertTrue(err.startsWith("Error: boom\nError: file not found: x.csv\nTip: Windows may hide extensions."), err);
        assertTrue(err.contains("Usage:\n  java -jar importguard.jar <file>"), err);
        assertTrue(err.endsWith("Exit codes: 0 = no errors (warnings allowed), 1 = errors found, 2 = usage or read error\n"), err);
        assertEquals("", out());
    }

    @Test
    void helpGoesToStandardOutput() {
        view.showHelp();
        assertTrue(out().startsWith("ImportGuard 0.1.0 - catch bad data before it reaches your ERP\n"), out());
        assertEquals("", err());
    }

    @Test
    void csvReportIsEscapedAndHasBom() throws Exception {
        List<Issue> issues = List.of(new Issue(3, "Name, long", "'a \"b\"' is not allowed"), Issue.warning(4, "ME", "ok"));
        assertEquals("\uFEFFrow,column,severity,message\n"
                + "3,\"Name, long\",ERROR,\"'a \"\"b\"\"' is not allowed\"\n"
                + "4,ME,WARNING,ok\n", CsvReportWriter.render(issues));
        Path file = dir.resolve("r.csv");
        CsvReportWriter.write(file, issues);
        assertEquals(CsvReportWriter.render(issues), Files.readString(file, StandardCharsets.UTF_8));
    }
}
