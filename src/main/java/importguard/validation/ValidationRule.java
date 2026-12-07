package importguard.validation;

import importguard.model.Issue;
import importguard.model.Table;

import java.util.List;

/**
 * Strategy for one validation check. The {@link Validator} calls {@link #start} once per table
 * (resolve columns, table-level checks) and then {@link #check} for every row, in rule order.
 * A rule instance may keep state (e.g. values seen so far), so build a fresh rule set per run.
 */
public interface ValidationRule {

    /** Called once before the rows are checked. */
    default void start(Table table, List<Issue> issues) {
    }

    /** Called for each data row. */
    default void check(Table.Row row, List<Issue> issues) {
    }
}
