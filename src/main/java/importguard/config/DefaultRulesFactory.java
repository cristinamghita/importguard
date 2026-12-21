package importguard.config;

import importguard.model.ColumnMapping;
import importguard.model.HeaderMode;
import importguard.model.Role;
import importguard.model.Table;
import importguard.util.Dates;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Factory for the rules used by auto mode, built from a detected column mapping:
 * code required + unique, name required, price required + positive, quantity non-negative,
 * unit present and a known unit of measure (warnings), valid_from a real date in the
 * pattern most values use.
 */
public final class DefaultRulesFactory {

    /** Units accepted by the unit check, in the order they appear in suggested rules files. */
    public static final List<String> UOM_LIST = Role.UNITS_OF_MEASURE;

    private DefaultRulesFactory() {
    }

    public static Config create(Table table, ColumnMapping mapping) {
        Config c = new Config();
        c.delimiter(table.delimiter());
        c.header(table.hasHeader() ? HeaderMode.YES : HeaderMode.NO);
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

    private static Optional<String> header(ColumnMapping mapping, Role role) {
        return Optional.ofNullable(mapping.header(role));
    }
}
