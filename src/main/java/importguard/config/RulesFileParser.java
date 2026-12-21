package importguard.config;

import importguard.model.HeaderMode;
import importguard.util.Dates;
import importguard.util.TextDecoder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** Parses a key=value rules file (lines starting with # are comments) into a {@link Config}. */
public final class RulesFileParser {

    private RulesFileParser() {
    }

    /** Reads a rules file (UTF-8 or Windows-1252). */
    public static Config load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException(file.toString());
        }
        return parse(TextDecoder.decode(Files.readAllBytes(file)).text());
    }

    /** @throws IllegalArgumentException with the line number for any invalid line */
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
                apply(c, key, value, rawValue);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Rules line " + (i + 1) + ": " + e.getMessage());
            }
        }
        return c;
    }

    private static void apply(Config c, String key, String value, String rawValue) {
        if (key.equals("delimiter")) {
            c.delimiter(parseDelimiter(value, rawValue));
        } else if (key.equals("header")) {
            c.header(switch (value.toLowerCase()) {
                case "true", "yes" -> HeaderMode.YES;
                case "false", "no" -> HeaderMode.NO;
                case "auto" -> HeaderMode.AUTO;
                default -> throw new IllegalArgumentException("header must be true, false or auto");
            });
        } else if (key.equals("required")) {
            c.required().addAll(list(value));
        } else if (key.equals("unique")) {
            c.unique().addAll(list(value));
        } else if (key.equals("warn.required")) {
            c.warnRequired().addAll(list(value));
        } else if (key.startsWith("number.")) {
            if (!Config.NUMBER_RULES.contains(value)) {
                throw new IllegalArgumentException("number rule must be one of " + Config.NUMBER_RULES + " but was '" + value + "'");
            }
            c.numbers().put(column(key, "number."), value);
        } else if (key.startsWith("date.")) {
            try {
                Dates.formatter(value);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("invalid date pattern '" + value + "'");
            }
            c.dates().put(column(key, "date."), value);
        } else if (key.startsWith("allowed.")) {
            c.allowed().put(column(key, "allowed."), list(value));
        } else if (key.startsWith("warn.allowed.")) {
            c.warnAllowed().put(column(key, "warn.allowed."), list(value));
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
}
