package importguard.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collection;
import java.util.List;

/** Strict date parsing plus detection of the most likely date pattern in a column. */
public final class Dates {

    /** Patterns tried by auto mode, written the way users write them in rules files. */
    public static final List<String> COMMON_PATTERNS = List.of(
            "yyyy-MM-dd", "dd.MM.yyyy", "dd/MM/yyyy", "MM/dd/yyyy", "yyyy/MM/dd",
            "dd-MM-yyyy", "d.M.yyyy", "yyyy.MM.dd");

    private Dates() {
    }

    /**
     * Builds a strict formatter. "yyyy" is mapped to "uuuu" because with ResolverStyle.STRICT
     * "yyyy" (year-of-era) would reject every date. Impossible dates such as 2025-02-30 are rejected.
     */
    public static DateTimeFormatter formatter(String pattern) {
        return DateTimeFormatter.ofPattern(pattern.replace('y', 'u')).withResolverStyle(ResolverStyle.STRICT);
    }

    public static boolean isValid(String value, String pattern) {
        return isValid(value, formatter(pattern));
    }

    public static boolean isValid(String value, DateTimeFormatter formatter) {
        try {
            LocalDate.parse(value.trim(), formatter);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    public static boolean isAnyDate(String value) {
        for (String p : COMMON_PATTERNS) {
            if (isValid(value, p)) {
                return true;
            }
        }
        return false;
    }

    /** The pattern that matches the most values, or null if none matches any value. */
    public static String bestPattern(Collection<String> values) {
        String best = null;
        int bestCount = 0;
        for (String p : COMMON_PATTERNS) {
            DateTimeFormatter f = formatter(p);
            int c = 0;
            for (String v : values) {
                if (!v.isBlank() && isValid(v, f)) {
                    c++;
                }
            }
            if (c > bestCount) {
                best = p;
                bestCount = c;
            }
        }
        return best;
    }
}
