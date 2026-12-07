package importguard.detection;

import importguard.model.Role;
import importguard.model.Table;
import importguard.util.Dates;
import importguard.util.NumberParser;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Value statistics for one column, computed on up to {@value #SAMPLE_ROWS} rows. */
final class ColumnStats {

    /** How well a column's values fit a role. */
    enum Fit { GOOD, NEUTRAL, BAD }

    static final int SAMPLE_ROWS = 1000;

    int nonEmpty;
    double numericRatio;
    double decimalRatio;
    double dateRatio;
    double uomRatio;
    double uniqueRatio;
    double spaceRatio;
    double letterRatio;
    double avgLength;
    boolean longIntegers;

    static ColumnStats of(Table table, int column) {
        ColumnStats s = new ColumnStats();
        int numeric = 0;
        int decimal = 0;
        int dates = 0;
        int uom = 0;
        int spaces = 0;
        int letters = 0;
        int longInts = 0;
        long totalLength = 0;
        Set<String> distinct = new HashSet<>();
        int n = 0;
        for (Table.Row row : table.rows()) {
            if (n++ >= SAMPLE_ROWS) {
                break;
            }
            String v = row.get(column).trim();
            if (v.isEmpty()) {
                continue;
            }
            s.nonEmpty++;
            totalLength += v.length();
            distinct.add(v.toLowerCase(Locale.ROOT));
            boolean isDate = Dates.isAnyDate(v);
            if (isDate) {
                dates++;
            } else if (NumberParser.isNumber(v)) {
                numeric++;
                if (NumberParser.looksDecimal(v)) {
                    decimal++;
                } else if (v.replaceAll("\\D", "").length() >= 6) {
                    longInts++;
                }
            }
            if (Role.isUnitOfMeasure(v)) {
                uom++;
            }
            if (v.contains(" ")) {
                spaces++;
            }
            if (v.chars().anyMatch(Character::isLetter)) {
                letters++;
            }
        }
        if (s.nonEmpty == 0) {
            return s;
        }
        double total = s.nonEmpty;
        s.numericRatio = numeric / total;
        s.decimalRatio = numeric == 0 ? 0 : decimal / (double) numeric;
        s.dateRatio = dates / total;
        s.uomRatio = uom / total;
        s.uniqueRatio = distinct.size() / total;
        s.spaceRatio = spaces / total;
        s.letterRatio = letters / total;
        s.avgLength = totalLength / total;
        s.longIntegers = numeric > 0 && longInts >= numeric * 0.8;
        return s;
    }

    Fit fit(Role role) {
        if (nonEmpty == 0) {
            return Fit.NEUTRAL;
        }
        return switch (role) {
            case PRICE, QUANTITY -> numericRatio >= 0.8 ? Fit.GOOD : numericRatio < 0.5 ? Fit.BAD : Fit.NEUTRAL;
            case UNIT -> uomRatio >= 0.5 ? Fit.GOOD : (numericRatio > 0.5 || avgLength > 15) ? Fit.BAD : Fit.NEUTRAL;
            case VALID_FROM -> dateRatio >= 0.5 ? Fit.GOOD : dateRatio < 0.2 ? Fit.BAD : Fit.NEUTRAL;
            case NAME -> numericRatio > 0.8 ? Fit.BAD : Fit.NEUTRAL;
            case CODE -> avgLength > 40 ? Fit.BAD : Fit.NEUTRAL;
        };
    }

    String describe(Role role) {
        return switch (role) {
            case PRICE, QUANTITY -> "values " + ColumnDetector.pct(numericRatio) + " numeric";
            case UNIT -> "values " + ColumnDetector.pct(uomRatio) + " known units";
            case VALID_FROM -> "values " + ColumnDetector.pct(dateRatio) + " dates";
            case NAME -> "values " + ColumnDetector.pct(numericRatio) + " numeric";
            case CODE -> "average length " + Math.round(avgLength);
        };
    }
}
