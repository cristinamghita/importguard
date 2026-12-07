package importguard.validation;

import importguard.model.Issue;
import importguard.model.Table;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Reports every referenced column that is missing from the header (error or warning). */
public final class ColumnsExistRule implements ValidationRule {

    private final Set<String> errorColumns;
    private final Set<String> warningColumns;

    /** Columns in both sets are only reported once, as errors. */
    public ColumnsExistRule(Set<String> errorColumns, Set<String> warningColumns) {
        this.errorColumns = new LinkedHashSet<>(errorColumns);
        this.warningColumns = new LinkedHashSet<>(warningColumns);
        this.warningColumns.removeAll(this.errorColumns);
    }

    @Override
    public void start(Table table, List<Issue> issues) {
        int headerRow = table.hasHeader() ? 1 : 0;
        for (String col : errorColumns) {
            if (table.indexOf(col) < 0) {
                issues.add(new Issue(headerRow, col, "Column not found in header (columns: "
                        + String.join(", ", table.headers()) + ")"));
            }
        }
        for (String col : warningColumns) {
            if (table.indexOf(col) < 0) {
                issues.add(Issue.warning(headerRow, col, "Column not found in header"));
            }
        }
    }
}
