package importguard.config;

/** Writes a {@link Config} as a rules file that {@link RulesFileParser} can read back. */
public final class RulesFileWriter {

    private RulesFileWriter() {
    }

    /** @param comment header comment; each line is prefixed with "# " */
    public static String toRulesText(Config config, String comment) {
        StringBuilder sb = new StringBuilder();
        for (String line : comment.split("\n")) {
            sb.append("# ").append(line).append('\n');
        }
        sb.append('\n');
        Character delimiter = config.delimiter();
        if (delimiter != null) {
            sb.append("delimiter=").append(delimiter == '\t' ? "tab" : String.valueOf(delimiter)).append('\n');
        }
        sb.append("header=").append(switch (config.header()) {
            case YES -> "true";
            case NO -> "false";
            case AUTO -> "auto";
        }).append('\n');
        if (!config.required().isEmpty()) {
            sb.append("required=").append(String.join(",", config.required())).append('\n');
        }
        if (!config.unique().isEmpty()) {
            sb.append("unique=").append(String.join(",", config.unique())).append('\n');
        }
        config.numbers().forEach((k, v) -> sb.append("number.").append(k).append('=').append(v).append('\n'));
        config.dates().forEach((k, v) -> sb.append("date.").append(k).append('=').append(v).append('\n'));
        config.allowed().forEach((k, v) -> sb.append("allowed.").append(k).append('=').append(String.join(",", v)).append('\n'));
        if (!config.warnRequired().isEmpty()) {
            sb.append("warn.required=").append(String.join(",", config.warnRequired())).append('\n');
        }
        config.warnAllowed().forEach((k, v) -> sb.append("warn.allowed.").append(k).append('=').append(String.join(",", v)).append('\n'));
        return sb.toString();
    }
}
