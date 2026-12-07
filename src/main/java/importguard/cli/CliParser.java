package importguard.cli;

import importguard.model.Role;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns the raw argument array into {@link CliOptions}. Pure parsing: no printing, no file access.
 *
 * <ul>
 *   <li>-h/--help stops parsing immediately and returns options with {@code help = true}.</li>
 *   <li>--report, --suggest-rules and --map take a value either as {@code --opt value} or {@code --opt=value}.</li>
 *   <li>One positional argument means auto mode, two mean rules mode.</li>
 * </ul>
 */
public final class CliParser {

    private CliParser() {
    }

    /**
     * @throws UsageException           zero or more than two positional arguments
     * @throws IllegalArgumentException an invalid option or option value
     */
    public static CliOptions parse(String[] args) throws UsageException {
        CliOptions.Builder builder = CliOptions.builder();
        List<String> positional = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("-h") || a.equals("--help")) {
                return CliOptions.builder().help(true).build();
            } else if (a.equals("--report") || a.startsWith("--report=")) {
                String v = optionValue(args, i, "--report");
                if (!a.contains("=")) {
                    i++;
                }
                builder.report(Path.of(v));
            } else if (a.equals("--suggest-rules") || a.startsWith("--suggest-rules=")) {
                String v = optionValue(args, i, "--suggest-rules");
                if (!a.contains("=")) {
                    i++;
                }
                builder.suggestRules(Path.of(v));
            } else if (a.equals("--map") || a.startsWith("--map=")) {
                String v = optionValue(args, i, "--map");
                if (!a.startsWith("--map=")) {
                    i++;
                }
                int eq = v.indexOf('=');
                if (eq <= 0 || eq == v.length() - 1) {
                    throw new IllegalArgumentException("--map expects role=Header, e.g. --map \"price=Preis netto\"");
                }
                builder.override(Role.parse(v.substring(0, eq)), v.substring(eq + 1).trim());
            } else if (a.startsWith("--")) {
                throw new IllegalArgumentException("Unknown option " + a);
            } else {
                positional.add(a);
            }
        }
        if (positional.isEmpty() || positional.size() > 2) {
            throw new UsageException("expected <file> [rules-file], got " + positional.size() + " positional arguments");
        }
        builder.file(Path.of(positional.get(0)));
        if (positional.size() == 2) {
            builder.rulesFile(Path.of(positional.get(1)));
        }
        CliOptions options = builder.build();
        if (options.isRulesMode() && (!options.overrides().isEmpty() || options.suggestRules() != null)) {
            throw new IllegalArgumentException("--map and --suggest-rules only work in auto mode (without a rules file)");
        }
        return options;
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
}
