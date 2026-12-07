package importguard;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Command-line entry point.
 *
 * <pre>
 * Auto mode:  java -jar importguard.jar &lt;file&gt; [--map role=Header]... [--suggest-rules out.rules] [--report issues.csv]
 * Rules mode: java -jar importguard.jar &lt;file&gt; &lt;rules-file&gt; [--report issues.csv]
 * </pre>
 * Exit codes: 0 = no errors (warnings allowed), 1 = errors found, 2 = usage or read error.
 */
public final class Main {

    public static final String VERSION = "0.1.0";
    public static final int EXIT_OK = 0;
    public static final int EXIT_ISSUES = 1;
    public static final int EXIT_ERROR = 2;

    private Main() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        System.exit(run(args, out, err));
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        List<String> positional = new ArrayList<>();
        Map<Role, String> overrides = new EnumMap<>(Role.class);
        Path report = null;
        Path suggest = null;
        try {
            for (int i = 0; i < args.length; i++) {
                String a = args[i];
                if (a.equals("-h") || a.equals("--help")) {
                    usage(out);
                    return EXIT_OK;
                } else if (a.equals("--report") || a.startsWith("--report=")) {
                    String v = optionValue(args, i, "--report");
                    if (!a.contains("=")) {
                        i++;
                    }
                    report = Path.of(v);
                } else if (a.equals("--suggest-rules") || a.startsWith("--suggest-rules=")) {
                    String v = optionValue(args, i, "--suggest-rules");
                    if (!a.contains("=")) {
                        i++;
                    }
                    suggest = Path.of(v);
                } else if (a.equals("--map") || a.startsWith("--map=")) {
                    String v = optionValue(args, i, "--map");
                    if (!a.startsWith("--map=")) {
                        i++;
                    }
                    int eq = v.indexOf('=');
                    if (eq <= 0 || eq == v.length() - 1) {
                        throw new IllegalArgumentException("--map expects role=Header, e.g. --map \"price=Preis netto\"");
                    }
                    overrides.put(Role.parse(v.substring(0, eq)), v.substring(eq + 1).trim());
                } else if (a.startsWith("--")) {
                    throw new IllegalArgumentException("Unknown option " + a);
                } else {
                    positional.add(a);
                }
            }
            if (positional.isEmpty() || positional.size() > 2) {
                usage(err);
                return EXIT_ERROR;
            }
            Path file = Path.of(positional.get(0));
            boolean rulesMode = positional.size() == 2;
            if (rulesMode && (!overrides.isEmpty() || suggest != null)) {
                throw new IllegalArgumentException("--map and --suggest-rules only work in auto mode (without a rules file)");
            }

            out.println("ImportGuard " + VERSION);
            out.println("File:    " + file);
            List<Issue> issues = new ArrayList<>();
            Table table;
            if (rulesMode) {
                Path rulesFile = Path.of(positional.get(1));
                Config config = Config.load(rulesFile);
                table = TableReader.read(file, new TableReader.Options(config.delimiter(), config.header()));
                printTableInfo(out, table);
                out.println("Rules:   " + rulesFile);
                issues.addAll(Validator.validate(table, config));
            } else {
                table = TableReader.read(file, TableReader.Options.auto());
                printTableInfo(out, table);
                out.println("Rules:   automatic (no rules file)");
                ColumnDetector.Mapping mapping = ColumnDetector.detect(table, overrides);
                printMapping(out, table, mapping);
                Config config = DefaultRules.build(table, mapping);
                issues.addAll(DefaultRules.missingRoles(table, mapping));
                issues.addAll(Validator.validate(table, config));
                if (suggest != null) {
                    Files.writeString(suggest, config.toRulesText(
                            "Rules suggested by ImportGuard " + VERSION + " for " + file.getFileName()
                                    + "\nReview and adjust, then run: java -jar importguard.jar <file> " + suggest.getFileName()),
                            StandardCharsets.UTF_8);
                    out.println();
                    out.println("Suggested rules written to " + suggest);
                }
            }
            printIssues(out, issues);
            if (report != null) {
                writeReport(report, issues);
                out.println("Report written to " + report);
            }
            return issues.stream().anyMatch(Issue::isError) ? EXIT_ISSUES : EXIT_OK;
        } catch (NoSuchFileException e) {
            err.println("Error: file not found: " + e.getFile());
            err.println("Tip: Windows may hide extensions. Check for names like 'products.rules.txt' (enable File name extensions in Explorer).");
            return EXIT_ERROR;
        } catch (IOException | IllegalArgumentException e) {
            err.println("Error: " + e.getMessage());
            return EXIT_ERROR;
        }
    }

    private static String optionValue(String[] args, int i, String name) {
        String a = args[i];
        if (a.startsWith(name + "=")) {
            return a.substring(name.length() + 1);
        }
        if (i + 1 >= args.length) {
            throw new IllegalArgumentException(name + " needs a value");
        }
        return args[i + 1];
    }

    private static void printTableInfo(PrintStream out, Table table) {
        out.println("Format:  " + table.details());
        out.println("Rows:    " + table.rows().size() + " data rows, " + table.headers().size() + " columns");
    }

    private static void printMapping(PrintStream out, Table table, ColumnDetector.Mapping mapping) {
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
        printColumns(out, lines);
        List<String> unused = new ArrayList<>(table.headers());
        mapping.matches().values().forEach(m -> unused.remove(m.header()));
        if (!unused.isEmpty()) {
            out.println("  Not used: " + String.join(", ", unused));
        }
    }

    private static void printIssues(PrintStream out, List<Issue> issues) {
        out.println();
        long errors = issues.stream().filter(Issue::isError).count();
        long warnings = issues.size() - errors;
        if (issues.isEmpty()) {
            out.println("No issues found. The file is clean.");
            return;
        }
        out.println("Issues");
        List<String[]> lines = new ArrayList<>();
        lines.add(new String[]{"Row", "Column", "Level", "Problem"});
        for (Issue i : issues) {
            lines.add(new String[]{String.valueOf(i.row()), i.column(), i.severity().name(), i.message()});
        }
        printColumns(out, lines);
        out.println();
        out.println("Found " + errors + " error" + (errors == 1 ? "" : "s") + " and " + warnings + " warning"
                + (warnings == 1 ? "" : "s") + ".");
    }

    private static void printColumns(PrintStream out, List<String[]> lines) {
        int cols = lines.get(0).length;
        int[] w = new int[cols];
        for (String[] l : lines) {
            for (int c = 0; c < cols - 1; c++) {
                w[c] = Math.max(w[c], l[c].length());
            }
        }
        for (String[] l : lines) {
            StringBuilder sb = new StringBuilder("  ");
            for (int c = 0; c < cols - 1; c++) {
                sb.append(String.format("%-" + (w[c] + 2) + "s", l[c]));
            }
            sb.append(l[cols - 1]);
            out.println(sb.toString().stripTrailing());
        }
    }

    /** Writes issues as a UTF-8 CSV (with BOM so Excel opens it correctly). */
    static void writeReport(Path report, List<Issue> issues) throws IOException {
        StringBuilder sb = new StringBuilder("\uFEFFrow,column,severity,message\n");
        for (Issue i : issues) {
            sb.append(i.row()).append(',').append(csv(i.column())).append(',')
                    .append(i.severity()).append(',').append(csv(i.message())).append('\n');
        }
        Files.writeString(report, sb.toString(), StandardCharsets.UTF_8);
    }

    private static String csv(String v) {
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static void usage(PrintStream out) {
        out.println("ImportGuard " + VERSION + " - catch bad data before it reaches your ERP");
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
