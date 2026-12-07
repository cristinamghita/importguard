package importguard;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Applies a {@link Config} to a {@link Table} and collects every violation as an {@link Issue}. */
public final class Validator {

    private Validator() {
    }

    public static List<Issue> validate(Table table, Config config) {
        List<Issue> issues = new ArrayList<>();
        int headerRow = table.hasHeader() ? 1 : 0;

        // 1. Every column referenced by an error rule must exist.
        Set<String> errorColumns = new LinkedHashSet<>();
        errorColumns.addAll(config.required());
        errorColumns.addAll(config.unique());
        errorColumns.addAll(config.numbers().keySet());
        errorColumns.addAll(config.dates().keySet());
        errorColumns.addAll(config.allowed().keySet());
        for (String col : errorColumns) {
            if (table.indexOf(col) < 0) {
                issues.add(new Issue(headerRow, col, "Column not found in header (columns: "
                        + String.join(", ", table.headers()) + ")"));
            }
        }
        Set<String> warnColumns = new LinkedHashSet<>(config.warnRequired());
        warnColumns.addAll(config.warnAllowed().keySet());
        warnColumns.removeAll(errorColumns);
        for (String col : warnColumns) {
            if (table.indexOf(col) < 0) {
                issues.add(Issue.warning(headerRow, col, "Column not found in header"));
            }
        }

        Map<String, DateTimeFormatter> formatters = new HashMap<>();
        config.dates().forEach((col, pattern) -> formatters.put(col, Dates.formatter(pattern)));
        Map<String, Map<String, Integer>> seen = new HashMap<>();
        Map<String, Set<String>> warnAllowedUpper = new HashMap<>();
        config.warnAllowed().forEach((col, values) -> warnAllowedUpper.put(col,
                values.stream().map(Validator::loose).collect(Collectors.toSet())));

        int width = table.headers().size();
        for (Table.Row row : table.rows()) {
            int r = row.number();

            if (table.delimiter() != null && row.cells().size() > width
                    && row.cells().subList(width, row.cells().size()).stream().anyMatch(s -> !s.isBlank())) {
                issues.add(Issue.warning(r, "-", "Row has " + row.cells().size() + " values but the header has "
                        + width + " columns (check the delimiter or quotes)"));
            }

            for (String col : config.required()) {
                int i = table.indexOf(col);
                if (i >= 0 && row.get(i).isBlank()) {
                    issues.add(new Issue(r, col, "Required value is missing"));
                }
            }
            for (String col : config.warnRequired()) {
                int i = table.indexOf(col);
                if (i >= 0 && row.get(i).isBlank() && !config.required().contains(col)) {
                    issues.add(Issue.warning(r, col, "Value is missing"));
                }
            }
            for (String col : config.unique()) {
                int i = table.indexOf(col);
                String v = i >= 0 ? row.get(i).trim() : "";
                if (!v.isEmpty()) {
                    Integer first = seen.computeIfAbsent(col, k -> new HashMap<>()).putIfAbsent(v, r);
                    if (first != null) {
                        issues.add(new Issue(r, col, "Duplicate value '" + v + "' (first seen in row " + first + ")"));
                    }
                }
            }
            config.numbers().forEach((col, rule) -> {
                int i = table.indexOf(col);
                String v = i >= 0 ? row.get(i).trim() : "";
                if (v.isEmpty()) {
                    return;
                }
                BigDecimal n = NumberParser.parse(v);
                if (n == null) {
                    issues.add(new Issue(r, col, "'" + v + "' is not a number"));
                } else if (rule.equals("positive") && n.signum() <= 0) {
                    issues.add(new Issue(r, col, "Must be positive ('" + v + "')"));
                } else if (rule.equals("nonNegative") && n.signum() < 0) {
                    issues.add(new Issue(r, col, "Must not be negative ('" + v + "')"));
                }
            });
            config.dates().forEach((col, pattern) -> {
                int i = table.indexOf(col);
                String v = i >= 0 ? row.get(i).trim() : "";
                if (!v.isEmpty() && !Dates.isValid(v, formatters.get(col))) {
                    issues.add(new Issue(r, col, "'" + v + "' is not a valid " + pattern + " date"));
                }
            });
            config.allowed().forEach((col, values) -> {
                int i = table.indexOf(col);
                String v = i >= 0 ? row.get(i).trim() : "";
                if (!v.isEmpty() && !values.contains(v)) {
                    issues.add(new Issue(r, col, "'" + v + "' is not an allowed value (allowed: "
                            + String.join(", ", values) + ")"));
                }
            });
            config.warnAllowed().forEach((col, values) -> {
                int i = table.indexOf(col);
                String v = i >= 0 ? row.get(i).trim() : "";
                if (!v.isEmpty() && !warnAllowedUpper.get(col).contains(loose(v))) {
                    issues.add(Issue.warning(r, col, "'" + v + "' is not a recognised value (expected e.g. "
                            + values.stream().limit(8).collect(Collectors.joining(", "))
                            + (values.size() > 8 ? ", ..." : "") + ")"));
                }
            });
        }

        List<String> order = table.headers();
        issues.sort(Comparator.comparingInt(Issue::row)
                .thenComparingInt(i -> order.indexOf(i.column()) < 0 ? -1 : order.indexOf(i.column())));
        return issues;
    }

    /** Case, accents, dots and spaces ignored: "Stk." matches "STK". */
    private static String loose(String v) {
        return Role.normalize(v).replace(" ", "").toUpperCase(Locale.ROOT);
    }
}
