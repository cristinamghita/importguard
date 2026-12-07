package importguard.validation;

import importguard.model.Issue;
import importguard.util.Dates;

import java.time.format.DateTimeFormatter;
import java.util.List;

/** The value must be a real date in the given pattern (strict: 2025-02-30 is rejected). */
public final class DateRule extends ColumnRule {

    private final String pattern;
    private final DateTimeFormatter formatter;

    public DateRule(String column, String pattern) {
        super(column);
        this.pattern = pattern;
        this.formatter = Dates.formatter(pattern);
    }

    @Override
    protected void checkValue(int row, String value, List<Issue> issues) {
        if (!Dates.isValid(value, formatter)) {
            issues.add(new Issue(row, column, "'" + value + "' is not a valid " + pattern + " date"));
        }
    }
}
