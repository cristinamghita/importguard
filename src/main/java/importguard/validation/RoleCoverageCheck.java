package importguard.validation;

import importguard.model.ColumnMapping;
import importguard.model.Issue;
import importguard.model.Role;
import importguard.model.Table;

import java.util.ArrayList;
import java.util.List;

/** Auto mode: reports core roles that could not be detected (code/name/price = error, unit = warning). */
public final class RoleCoverageCheck {

    private RoleCoverageCheck() {
    }

    public static List<Issue> missingRoles(Table table, ColumnMapping mapping) {
        List<Issue> issues = new ArrayList<>();
        int headerRow = table.hasHeader() ? 1 : 0;
        for (Role role : List.of(Role.CODE, Role.NAME, Role.PRICE)) {
            if (mapping.get(role).isEmpty()) {
                issues.add(new Issue(headerRow, "-", "No column detected for the product " + role.key()
                        + ". Use --map " + role.key() + "=<column header>"));
            }
        }
        if (mapping.get(Role.UNIT).isEmpty()) {
            issues.add(Issue.warning(headerRow, "-",
                    "No unit of measure column detected. Use --map unit=<column header> if there is one"));
        }
        return issues;
    }
}
