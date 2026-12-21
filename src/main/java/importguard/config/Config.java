package importguard.config;

import importguard.model.HeaderMode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Validation rules (the "rules file" model). Read with {@link RulesFileParser}, written with
 * {@link RulesFileWriter}, generated for auto mode by {@link DefaultRulesFactory}.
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
 * Lists and maps keep insertion order, which is also the order in which issues are reported.
 */
public final class Config {

    public static final List<String> NUMBER_RULES = List.of("positive", "nonNegative", "any");

    private Character delimiter;
    private HeaderMode header = HeaderMode.YES;
    private final List<String> required = new ArrayList<>();
    private final List<String> unique = new ArrayList<>();
    private final Map<String, String> numbers = new LinkedHashMap<>();
    private final Map<String, String> dates = new LinkedHashMap<>();
    private final Map<String, List<String>> allowed = new LinkedHashMap<>();
    private final List<String> warnRequired = new ArrayList<>();
    private final Map<String, List<String>> warnAllowed = new LinkedHashMap<>();

    /** Delimiter for text files, or null to auto-detect. */
    public Character delimiter() {
        return delimiter;
    }

    public Config delimiter(Character d) {
        this.delimiter = d;
        return this;
    }

    public HeaderMode header() {
        return header;
    }

    public Config header(HeaderMode h) {
        this.header = h;
        return this;
    }

    public List<String> required() {
        return required;
    }

    public List<String> unique() {
        return unique;
    }

    /** Column -&gt; positive | nonNegative | any. */
    public Map<String, String> numbers() {
        return numbers;
    }

    /** Column -&gt; date pattern. */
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
