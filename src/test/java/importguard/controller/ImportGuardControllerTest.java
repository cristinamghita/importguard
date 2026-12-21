package importguard.controller;

import importguard.model.ColumnMapping;
import importguard.model.Issue;
import importguard.model.Role;
import importguard.model.Table;
import importguard.testsupport.TestData;
import importguard.view.ReportView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The controller is tested against a recording view: no console involved. */
class ImportGuardControllerTest {

    /** Records the sequence of view calls. */
    private static final class RecordingView implements ReportView {
        final List<String> calls = new ArrayList<>();
        List<Issue> issues;
        ColumnMapping mapping;

        @Override public void showHelp() { calls.add("help"); }
        @Override public void showUsageError() { calls.add("usage"); }
        @Override public void showError(String message) { calls.add("error:" + message); }
        @Override public void showFileNotFound(String file) { calls.add("notFound"); }
        @Override public void showStart(Path file) { calls.add("start"); }
        @Override public void showTable(Table table) { calls.add("table"); }
        @Override public void showRules(Path rulesFile) { calls.add(rulesFile == null ? "rules:auto" : "rules:file"); }
        @Override public void showMapping(Table table, ColumnMapping m) { calls.add("mapping"); mapping = m; }
        @Override public void showSuggestedRulesWritten(Path file) { calls.add("suggested"); }
        @Override public void showIssues(List<Issue> list) { calls.add("issues"); issues = list; }
        @Override public void showReportWritten(Path file) { calls.add("report"); }
    }

    @TempDir
    Path dir;

    private final RecordingView view = new RecordingView();
    private final ImportGuardController controller = new ImportGuardController(view);

    private Path write(String name, String content) throws Exception {
        Path p = dir.resolve(name);
        Files.writeString(p, content, StandardCharsets.UTF_8);
        return p;
    }

    @Test
    void autoModeDrivesTheViewInOrder() throws Exception {
        Path csv = write("p.csv", TestData.PRODUCTS_CSV);
        Path rules = dir.resolve("s.rules");
        Path report = dir.resolve("r.csv");
        int code = controller.run(new String[]{csv.toString(), "--suggest-rules", rules.toString(), "--report", report.toString()});
        assertEquals(ExitCode.ISSUES, code);
        assertEquals(List.of("start", "table", "rules:auto", "mapping", "suggested", "issues", "report"), view.calls);
        assertEquals("price", view.mapping.header(Role.PRICE));
        assertTrue(Files.readString(rules).contains("number.price=positive"));
        assertTrue(Files.exists(report));
    }

    @Test
    void rulesModeSkipsDetection() throws Exception {
        Path csv = write("p.csv", "product_code,name,price\nA,Bolt,1\n");
        Path rules = write("p.rules", TestData.PRODUCTS_RULES);
        assertEquals(ExitCode.ISSUES, controller.run(new String[]{csv.toString(), rules.toString()}));
        assertEquals(List.of("start", "table", "rules:file", "issues"), view.calls);
        assertTrue(view.issues.stream().allMatch(i -> i.message().startsWith("Column not found")), view.issues.toString());
    }

    @Test
    void warningsOnlyExitWithZero() throws Exception {
        Path csv = write("w.csv", "code,name,price\nA,Bolt,1\n");
        assertEquals(ExitCode.OK, controller.run(new String[]{csv.toString()}));
        assertTrue(!view.issues.isEmpty() && view.issues.stream().noneMatch(Issue::isError), view.issues.toString());
    }

    @Test
    void errorsMapToExitCodeTwo() throws Exception {
        assertEquals(ExitCode.OK, controller.run(new String[]{"--help"}));
        assertEquals(ExitCode.ERROR, controller.run(new String[0]));
        assertEquals(ExitCode.ERROR, controller.run(new String[]{dir.resolve("missing.csv").toString()}));
        assertEquals(ExitCode.ERROR, controller.run(new String[]{"a.csv", "--nope"}));
        Path badRules = write("bad.rules", "requird=x\n");
        assertEquals(ExitCode.ERROR, controller.run(new String[]{write("a.csv", "a\n1\n").toString(), badRules.toString()}));
        assertEquals("help", view.calls.get(0));
        assertEquals("usage", view.calls.get(1));
        assertEquals("notFound", view.calls.get(3));
        assertEquals("error:Unknown option --nope", view.calls.get(4));
        assertTrue(view.calls.get(view.calls.size() - 1).startsWith("error:Rules line 1"), view.calls.toString());
    }
}
