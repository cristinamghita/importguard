package importguard.validation;

import importguard.config.Config;
import importguard.model.Issue;
import importguard.model.Table;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Runs a list of {@link ValidationRule} strategies over a {@link Table}: every rule's
 * {@code start} hook first, then row by row, every rule in order. Issues are sorted by row and
 * then by column position (issues not tied to a header column come first); the sort is stable,
 * so issues on the same cell keep rule order.
 */
public final class Validator {

    private final List<ValidationRule> rules;

    public Validator(List<ValidationRule> rules) {
        this.rules = List.copyOf(rules);
    }

    /** Convenience: validates with the rules built from a {@link Config}. */
    public static List<Issue> validate(Table table, Config config) {
        return new Validator(RuleSetFactory.fromConfig(config)).validate(table);
    }

    public List<Issue> validate(Table table) {
        List<Issue> issues = new ArrayList<>();
        for (ValidationRule rule : rules) {
            rule.start(table, issues);
        }
        for (Table.Row row : table.rows()) {
            for (ValidationRule rule : rules) {
                rule.check(row, issues);
            }
        }
        List<String> order = table.headers();
        issues.sort(Comparator.comparingInt(Issue::row)
                .thenComparingInt(i -> order.indexOf(i.column()) < 0 ? -1 : order.indexOf(i.column())));
        return issues;
    }
}
