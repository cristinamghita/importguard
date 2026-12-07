package importguard.validation;

import importguard.model.Issue;

import java.util.List;

/** ERROR unless the value is exactly one of the listed values. */
public final class AllowedValuesRule extends ColumnRule {

    private final List<String> values;

    public AllowedValuesRule(String column, List<String> values) {
        super(column);
        this.values = List.copyOf(values);
    }

    @Override
    protected void checkValue(int row, String value, List<Issue> issues) {
        if (!values.contains(value)) {
            issues.add(new Issue(row, column, "'" + value + "' is not an allowed value (allowed: "
                    + String.join(", ", values) + ")"));
        }
    }
}
