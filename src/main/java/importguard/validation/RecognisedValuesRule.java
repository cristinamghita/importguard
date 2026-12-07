package importguard.validation;

import importguard.model.Issue;
import importguard.util.Text;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** WARNING unless the value matches a listed value, ignoring case, accents, dots and spaces ("Stk." = "STK"). */
public final class RecognisedValuesRule extends ColumnRule {

    private final List<String> values;
    private final Set<String> looseValues;

    public RecognisedValuesRule(String column, List<String> values) {
        super(column);
        this.values = List.copyOf(values);
        this.looseValues = values.stream().map(Text::loose).collect(Collectors.toSet());
    }

    @Override
    protected void checkValue(int row, String value, List<Issue> issues) {
        if (!looseValues.contains(Text.loose(value))) {
            issues.add(Issue.warning(row, column, "'" + value + "' is not a recognised value (expected e.g. "
                    + values.stream().limit(8).collect(Collectors.joining(", "))
                    + (values.size() > 8 ? ", ..." : "") + ")"));
        }
    }
}
