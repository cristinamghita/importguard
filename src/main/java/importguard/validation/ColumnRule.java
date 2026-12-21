package importguard.validation;

import importguard.model.Issue;
import importguard.model.Table;

import java.util.List;

/**
 * Template for rules that check the values of one column: resolves the column index in
 * {@link #start} and passes each trimmed, non-empty value to {@link #checkValue}.
 * A missing column is reported by {@link ColumnsExistRule}, so here it simply yields no issues.
 */
public abstract class ColumnRule implements ValidationRule {

    protected final String column;
    private int index = -1;

    protected ColumnRule(String column) {
        this.column = column;
    }

    public String column() {
        return column;
    }

    @Override
    public void start(Table table, List<Issue> issues) {
        index = table.indexOf(column);
    }

    @Override
    public void check(Table.Row row, List<Issue> issues) {
        if (index < 0) {
            return;
        }
        String raw = row.get(index);
        if (checksBlankValues()) {
            checkRaw(row.number(), raw, issues);
        } else if (!raw.trim().isEmpty()) {
            checkValue(row.number(), raw.trim(), issues);
        }
    }

    /** Override and return true to receive blank values through {@link #checkRaw}. */
    protected boolean checksBlankValues() {
        return false;
    }

    /** Receives every value (including blanks) when {@link #checksBlankValues()} is true. */
    protected void checkRaw(int row, String raw, List<Issue> issues) {
    }

    /** Receives each trimmed, non-empty value. */
    protected void checkValue(int row, String value, List<Issue> issues) {
    }
}
