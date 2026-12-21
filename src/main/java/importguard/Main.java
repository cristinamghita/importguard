package importguard;

import importguard.controller.ImportGuardController;
import importguard.view.ConsoleReportView;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Command-line entry point. Wires the console view to the controller and exits with its code.
 *
 * <pre>
 * Auto mode:  java -jar importguard.jar &lt;file&gt; [--map role=Header]... [--suggest-rules out.rules] [--report issues.csv]
 * Rules mode: java -jar importguard.jar &lt;file&gt; &lt;rules-file&gt; [--report issues.csv]
 * </pre>
 * Exit codes: 0 = no errors (warnings allowed), 1 = errors found, 2 = usage or read error.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        System.exit(run(args, out, err));
    }

    /** Runs ImportGuard against the given streams and returns the exit code (no System.exit). */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        return new ImportGuardController(new ConsoleReportView(out, err)).run(args);
    }
}
