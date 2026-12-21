package importguard.cli;

import importguard.model.Role;

import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Immutable result of parsing the command line. Built with {@link Builder} by {@link CliParser}.
 *
 * @param help         -h/--help was given; all other fields are then irrelevant
 * @param file         the file to check
 * @param rulesFile    rules file (rules mode), or {@code null} for auto mode
 * @param overrides    --map role=Header overrides (auto mode)
 * @param report       --report target, or {@code null}
 * @param suggestRules --suggest-rules target, or {@code null}
 */
public record CliOptions(boolean help, Path file, Path rulesFile, Map<Role, String> overrides,
                         Path report, Path suggestRules) {

    public CliOptions {
        overrides = overrides.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(overrides));
    }

    public boolean isRulesMode() {
        return rulesFile != null;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Step-by-step construction of {@link CliOptions}. */
    public static final class Builder {
        private boolean help;
        private Path file;
        private Path rulesFile;
        private final Map<Role, String> overrides = new EnumMap<>(Role.class);
        private Path report;
        private Path suggestRules;

        private Builder() {
        }

        public Builder help(boolean help) {
            this.help = help;
            return this;
        }

        public Builder file(Path file) {
            this.file = file;
            return this;
        }

        public Builder rulesFile(Path rulesFile) {
            this.rulesFile = rulesFile;
            return this;
        }

        public Builder override(Role role, String header) {
            overrides.put(role, header);
            return this;
        }

        public Builder report(Path report) {
            this.report = report;
            return this;
        }

        public Builder suggestRules(Path suggestRules) {
            this.suggestRules = suggestRules;
            return this;
        }

        public CliOptions build() {
            return new CliOptions(help, file, rulesFile, overrides, report, suggestRules);
        }
    }
}
