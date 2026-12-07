package importguard.validation;

import importguard.model.Issue;
import importguard.model.Table;

import java.util.List;

/** Warns about delimited-text rows with more non-empty values than the header has columns. */
public final class RowWidthRule implements ValidationRule {

    private boolean active;
    private int width;

    @Override
    public void start(Table table, List<Issue> issues) {
        active = table.delimiter() != null;
        width = table.headers().size();
    }

    @Override
    public void check(Table.Row row, List<Issue> issues) {
        List<String> cells = row.cells();
        if (active && cells.size() > width && cells.subList(width, cells.size()).stream().anyMatch(s -> !s.isBlank())) {
            issues.add(Issue.warning(row.number(), "-", "Row has " + cells.size() + " values but the header has "
                    + width + " columns (check the delimiter or quotes)"));
        }
    }
}
