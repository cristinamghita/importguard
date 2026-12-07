package importguard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Builds the rules used by auto mode from a detected column mapping:
 * code required + unique, name required, price required + positive, quantity non-negative,
 * unit present and a known unit of measure (warnings), valid_from a real date in the
 * pattern most values use.
 */
public final class DefaultRules {

    /** Units accepted by the unit check, in the order they appear in suggested rules files. */
    public static final List<String> UOM_LIST = Role.UNITS_OF_MEASURE;

    private DefaultRules() {
    }

    public static Config build(Table table, ColumnDetector.Mapping mapping) {
        Config c = new Config();
        c.delimiter(table.delimiter());
        c.header(table.hasHeader() ? TableReader.HeaderMode.YES : TableReader.HeaderMode.NO);
        header(mapping, Role.CODE).ifPresent(h -> {
            c.required().add(h);
            c.unique().add(h);
        });
        header(mapping, Role.NAME).ifPresent(h -> c.required().add(h));
        header(mapping, Role.PRICE).ifPresent(h -> {
            c.required().add(h);
            c.numbers().put(h, "positive");
        });
        header(mapping, Role.QUANTITY).ifPresent(h -> c.numbers().put(h, "nonNegative"));
        header(mapping, Role.UNIT).ifPresent(h -> {
            c.warnRequired().add(h);
            c.warnAllowed().put(h, UOM_LIST);
        });
        mapping.get(Role.VALID_FROM).ifPresent(m -> {
            List<String> values = new ArrayList<>();
            table.rows().forEach(r -> values.add(r.get(m.column())));
            String pattern = Dates.bestPattern(values);
            if (pattern != null) {
                c.dates().put(m.header(), pattern);
            }
        });
        return c;
    }

    /** Issues for core roles that could not be detected at all. */
    public static List<Issue> missingRoles(Table table, ColumnDetector.Mapping mapping) {
        List<Issue> issues = new ArrayList<>();
        int headerRow = table.hasHeader() ? 1 : 0;
        for (Role role : List.of(Role.CODE, Role.NAME, Role.PRICE)) {
            if (mapping.get(role).isEmpty()) {
                issues.add(new Issue(headerRow, "-", "No column detected for the product " + role.key()
                        + ". Use --map " + role.key() + "=<column header>"));
            }
        }
        if (mapping.get(Role.UNIT).isEmpty()) {
            issues.add(Issue.warning(headerRow, "-", "No unit of measure column detected. Use --map unit=<column header> if there is one"));
        }
        return issues;
    }

    private static Optional<String> header(ColumnDetector.Mapping mapping, Role role) {
        return Optional.ofNullable(mapping.header(role));
    }
}
