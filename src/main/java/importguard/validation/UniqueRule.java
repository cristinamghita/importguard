package importguard.validation;

import importguard.model.Issue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** No duplicate values in the column (exact match after trimming). Stateful: one instance per run. */
public final class UniqueRule extends ColumnRule {

    private final Map<String, Integer> firstSeen = new HashMap<>();

    public UniqueRule(String column) {
        super(column);
    }

    @Override
    protected void checkValue(int row, String value, List<Issue> issues) {
        Integer first = firstSeen.putIfAbsent(value, row);
        if (first != null) {
            issues.add(new Issue(row, column, "Duplicate value '" + value + "' (first seen in row " + first + ")"));
        }
    }
}
