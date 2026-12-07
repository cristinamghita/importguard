package importguard.util;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Lenient number parsing for import files: accepts decimal points and decimal commas
 * (12.90, 12,90), thousands separators (1.234,56 / 1,234.56 / 1 234,56) and a leading or
 * trailing currency symbol or code (12,90 €, EUR 12.90, 15 lei).
 */
public final class NumberParser {

    private static final Pattern CURRENCY_PREFIX =
            Pattern.compile("^(?i)(€|\\$|£|eur|ron|lei|usd|chf|gbp)\\s*");
    private static final Pattern CURRENCY_SUFFIX =
            Pattern.compile("\\s*(?i)(€|\\$|£|eur|ron|lei|usd|chf|gbp)$");
    private static final Pattern CHARS = Pattern.compile("[+-]?[0-9.,]*[0-9][0-9.,]*");

    private NumberParser() {
    }

    /** Returns the parsed number, or null if the text is not a number. */
    public static BigDecimal parse(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        s = CURRENCY_PREFIX.matcher(s).replaceFirst("");
        s = CURRENCY_SUFFIX.matcher(s).replaceFirst("");
        s = s.replace(" ", "").replace("\u00A0", "").replace("\u202F", "").replace("'", "");
        if (s.isEmpty() || !CHARS.matcher(s).matches()) {
            return null;
        }
        int dots = count(s, '.');
        int commas = count(s, ',');
        String normalized;
        if (dots > 0 && commas > 0) {
            char dec = s.lastIndexOf('.') > s.lastIndexOf(',') ? '.' : ',';
            char thousands = dec == '.' ? ',' : '.';
            if (count(s, dec) != 1 || !validGrouping(s.substring(0, s.lastIndexOf(dec)), thousands)) {
                return null;
            }
            normalized = s.replace(String.valueOf(thousands), "").replace(dec, '.');
        } else if (commas == 1) {
            normalized = s.replace(',', '.');
        } else if (commas > 1) {
            if (!validGrouping(s, ',')) {
                return null;
            }
            normalized = s.replace(",", "");
        } else if (dots > 1) {
            if (!validGrouping(s, '.')) {
                return null;
            }
            normalized = s.replace(".", "");
        } else {
            normalized = s;
        }
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean isNumber(String raw) {
        return parse(raw) != null;
    }

    /** True if the number has a non-zero fractional part or is written with a decimal separator. */
    public static boolean looksDecimal(String raw) {
        BigDecimal n = parse(raw);
        if (n == null) {
            return false;
        }
        return n.stripTrailingZeros().scale() > 0 || raw.matches(".*\\d[.,]\\d{1,2}\\s*\\D*$");
    }

    /** Integer part must be 1-3 digits followed by groups of exactly 3 digits. */
    private static boolean validGrouping(String integerPart, char sep) {
        String p = integerPart.replaceFirst("^[+-]", "");
        String[] groups = p.split(Pattern.quote(String.valueOf(sep)), -1);
        if (groups[0].isEmpty() || groups[0].length() > 3) {
            return false;
        }
        for (int i = 1; i < groups.length; i++) {
            if (groups[i].length() != 3) {
                return false;
            }
        }
        return true;
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }
}
