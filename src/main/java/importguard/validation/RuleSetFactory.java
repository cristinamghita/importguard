package importguard.validation;

import importguard.config.Config;
import importguard.model.Issue;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Factory that turns a {@link Config} into an ordered list of {@link ValidationRule} strategies.
 * The order defines how issues on the same row and column are listed, so it is fixed:
 * missing columns, row width, required, warn.required, unique, number, date, allowed, warn.allowed.
 */
public final class RuleSetFactory {

    private RuleSetFactory() {
    }

    public static List<ValidationRule> fromConfig(Config config) {
        List<ValidationRule> rules = new ArrayList<>();

        Set<String> errorColumns = new LinkedHashSet<>();
        errorColumns.addAll(config.required());
        errorColumns.addAll(config.unique());
        errorColumns.addAll(config.numbers().keySet());
        errorColumns.addAll(config.dates().keySet());
        errorColumns.addAll(config.allowed().keySet());
        Set<String> warningColumns = new LinkedHashSet<>(config.warnRequired());
        warningColumns.addAll(config.warnAllowed().keySet());
        rules.add(new ColumnsExistRule(errorColumns, warningColumns));

        rules.add(new RowWidthRule());
        config.required().forEach(col -> rules.add(new RequiredRule(col, Issue.Severity.ERROR)));
        config.warnRequired().stream()
                .filter(col -> !config.required().contains(col))
                .forEach(col -> rules.add(new RequiredRule(col, Issue.Severity.WARNING)));
        config.unique().forEach(col -> rules.add(new UniqueRule(col)));
        config.numbers().forEach((col, c) -> rules.add(new NumberRule(col, NumberRule.Constraint.parse(c))));
        config.dates().forEach((col, pattern) -> rules.add(new DateRule(col, pattern)));
        config.allowed().forEach((col, values) -> rules.add(new AllowedValuesRule(col, values)));
        config.warnAllowed().forEach((col, values) -> rules.add(new RecognisedValuesRule(col, values)));
        return rules;
    }
}
