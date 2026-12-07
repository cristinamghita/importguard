package importguard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Validation rules, loaded from a simple key=value file (lines starting with # are comments).
 *
 * <pre>
 * delimiter=,                      column separator (optional; auto-detected when missing)
 * header=true                      true (default), false or auto
 * required=a,b                     columns must exist and values must not be empty
 * unique=a                         no duplicate values
 * number.col=positive              positive | nonNegative | any
 * date.col=yyyy-MM-dd              strict date pattern
 * allowed.col=A,B,C                value must be one of these (exact match)
 * warn.required=c                  like required, but only a warning
 * warn.allowed.col=A,B             like allowed, case-insensitive, only a warning
 * </pre>
 */
public final class Config {

    public static final List<String> NUMBER_RULES = List.of("positive", "nonNegative", "any");

    private Character delimiter;
    private TableReader.HeaderMode header = TableReader.HeaderMode.YES;
    private final List<String> required = new ArrayList<>();
    private final List<String> unique = new ArrayList<>();
    private final Map<String, String> numbers = new LinkedHashMap<>();
    private final Map<String, String> dates = new LinkedHashMap<>();
    private final Map<String, List<String>> allowed = new LinkedHashMap<>();
    private final List<String> warnRequired = new ArrayList<>();
    private final Map<String, List<String>> warnAllowed = new LinkedHashMap<>();

    public static Config load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new java.nio.file.NoSuchFileException(file.toString());
        }
        String text = TextDecoder.decode(Files.readAllBytes(file)).text();
        return parse(text);
    }

    public static Config parse(String text) {
        Config c = new Config();
        String[] lines = text.split("\\r?\\n|\\r");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                throw new IllegalArgumentException("Rules line " + (i + 1) + ": expected key=value but got '" + line + "'");
            }
            String key = line.substring(0, eq).strip();
            String rawValue = line.substring(eq + 1);
            String value = rawValue.strip();
            try {
                c.apply(key, value, rawValue);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Rules line " + (i + 1) + ": " + e.getMessage());
            }
        }
        return c;
    }

    private void apply(String key, String value, String rawValue) {
        if (key.equals("delimiter")) {
            delimiter = parseDelimiter(value, rawValue);
        } else if (key.equals("header")) {
            header = switch (value.toLowerCase()) {
                case "true", "yes" -> TableReader.HeaderMode.YES;
                case "false", "no" -> TableReader.HeaderMode.NO;
                case "auto" -> TableReader.HeaderMode.AUTO;
                default -> throw new IllegalArgumentException("header must be true, false or auto");
            };
        } else if (key.equals("required")) {
            required.addAll(list(value));
        } else if (key.equals("unique")) {
            unique.addAll(list(value));
        } else if (key.equals("warn.required")) {
            warnRequired.addAll(list(value));
        } else if (key.startsWith("number.")) {
            if (!NUMBER_RULES.contains(value)) {
                throw new IllegalArgumentException("number rule must be one of " + NUMBER_RULES + " but was '" + value + "'");
            }
            numbers.put(column(key, "number."), value);
        } else if (key.startsWith("date.")) {
            try {
                Dates.formatter(value);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("invalid date pattern '" + value + "'");
            }
            dates.put(column(key, "date."), value);
        } else if (key.startsWith("allowed.")) {
            allowed.put(column(key, "allowed."), list(value));
        } else if (key.startsWith("warn.allowed.")) {
            warnAllowed.put(column(key, "warn.allowed."), list(value));
        } else {
            throw new IllegalArgumentException("unknown rule '" + key + "'");
        }
    }

    private static Character parseDelimiter(String value, String rawValue) {
        String v = value.toLowerCase();
        if (v.equals("tab") || v.equals("\\t") || rawValue.equals("\t")) {
            return '\t';
        }
        if (v.equals("auto") || v.isEmpty()) {
            return null;
        }
        if (value.length() != 1) {
            throw new IllegalArgumentException("delimiter must be a single character, 'tab' or 'auto'");
        }
        return value.charAt(0);
    }

    private static String column(String key, String prefix) {
        String col = key.substring(prefix.length()).strip();
        if (col.isEmpty()) {
            throw new IllegalArgumentException("missing column name in '" + key + "'");
        }
        return col;
    }

    private static List<String> list(String value) {
        return Arrays.stream(value.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** Writes the rules back as a rules file that {@link #load(Path)} can read. */
    public String toRulesText(String comment) {
        StringBuilder sb = new StringBuilder();
        for (String line : comment.split("\n")) {
            sb.append("# ").append(line).append('\n');
        }
        sb.append('\n');
        if (delimiter != null) {
            sb.append("delimiter=").append(delimiter == '\t' ? "tab" : String.valueOf(delimiter)).append('\n');
        }
        sb.append("header=").append(switch (header) {
            case YES -> "true";
            case NO -> "false";
            case AUTO -> "auto";
        }).append('\n');
        if (!required.isEmpty()) {
            sb.append("required=").append(String.join(",", required)).append('\n');
        }
        if (!unique.isEmpty()) {
            sb.append("unique=").append(String.join(",", unique)).append('\n');
        }
        numbers.forEach((k, v) -> sb.append("number.").append(k).append('=').append(v).append('\n'));
        dates.forEach((k, v) -> sb.append("date.").append(k).append('=').append(v).append('\n'));
        allowed.forEach((k, v) -> sb.append("allowed.").append(k).append('=').append(String.join(",", v)).append('\n'));
        if (!warnRequired.isEmpty()) {
            sb.append("warn.required=").append(String.join(",", warnRequired)).append('\n');
        }
        warnAllowed.forEach((k, v) -> sb.append("warn.allowed.").append(k).append('=').append(String.join(",", v)).append('\n'));
        return sb.toString();
    }

    public Character delimiter() {
        return delimiter;
    }

    public Config delimiter(Character d) {
        this.delimiter = d;
        return this;
    }

    public TableReader.HeaderMode header() {
        return header;
    }

    public Config header(TableReader.HeaderMode h) {
        this.header = h;
        return this;
    }

    public List<String> required() {
        return required;
    }

    public List<String> unique() {
        return unique;
    }

    public Map<String, String> numbers() {
        return numbers;
    }

    public Map<String, String> dates() {
        return dates;
    }

    public Map<String, List<String>> allowed() {
        return allowed;
    }

    public List<String> warnRequired() {
        return warnRequired;
    }

    public Map<String, List<String>> warnAllowed() {
        return warnAllowed;
    }
}
