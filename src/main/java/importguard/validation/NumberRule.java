package importguard.validation;

import importguard.model.Issue;
import importguard.util.NumberParser;

import java.math.BigDecimal;
import java.util.List;

/** The value must be a number; optionally positive or non-negative. */
public final class NumberRule extends ColumnRule {

    /** Allowed range of the number. */
    public enum Constraint {
        POSITIVE, NON_NEGATIVE, ANY;

        /** Parses the rules-file spelling: positive, nonNegative, any. */
        public static Constraint parse(String text) {
            return switch (text) {
                case "positive" -> POSITIVE;
                case "nonNegative" -> NON_NEGATIVE;
                case "any" -> ANY;
                default -> throw new IllegalArgumentException("Unknown number rule '" + text + "'");
            };
        }
    }

    private final Constraint constraint;

    public NumberRule(String column, Constraint constraint) {
        super(column);
        this.constraint = constraint;
    }

    @Override
    protected void checkValue(int row, String value, List<Issue> issues) {
        BigDecimal n = NumberParser.parse(value);
        if (n == null) {
            issues.add(new Issue(row, column, "'" + value + "' is not a number"));
        } else if (constraint == Constraint.POSITIVE && n.signum() <= 0) {
            issues.add(new Issue(row, column, "Must be positive ('" + value + "')"));
        } else if (constraint == Constraint.NON_NEGATIVE && n.signum() < 0) {
            issues.add(new Issue(row, column, "Must not be negative ('" + value + "')"));
        }
    }
}
