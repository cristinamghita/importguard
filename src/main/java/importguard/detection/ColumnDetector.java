package importguard.detection;

import importguard.model.ColumnMapping;
import importguard.model.ColumnMatch;
import importguard.model.Role;
import importguard.model.Table;
import importguard.util.Text;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out which column holds the product code, name, price, unit, quantity and valid-from date.
 *
 * <ol>
 *   <li>Header score: the normalized header is compared with each role's synonyms
 *       (exact match 0.95, whole-word match 0.85, inside a compound word 0.75, weak synonym 0.60).</li>
 *   <li>Content check: the header score is confirmed (+0.05) or halved when the values do not fit
 *       (e.g. a "price" column that is mostly text).</li>
 *   <li>Content score: independent of the header, the values themselves suggest a role
 *       (numbers with decimals = price, whole numbers = quantity, known UoM = unit, dates = valid_from,
 *       unique short codes = code, longer text = name). Content alone tops out at 0.70.</li>
 *   <li>Assignment: the best (role, column) pair is taken first, then the next best, so a column
 *       never gets two roles. Pairs below {@value #MIN_CONFIDENCE} are ignored.</li>
 * </ol>
 */
public final class ColumnDetector {

    public static final double MIN_CONFIDENCE = 0.35;

    private record Score(double value, String reason) {
        static final Score NONE = new Score(0, "");

        Score max(Score other) {
            return other.value > value ? other : this;
        }
    }

    private ColumnDetector() {
    }

    public static ColumnMapping detect(Table table) {
        return detect(table, Map.of());
    }

    /**
     * @param overrides role -&gt; header text (from --map). The header is resolved with
     *                  {@link #resolveColumn(Table, String)}; overrides always win with confidence 1.0.
     */
    public static ColumnMapping detect(Table table, Map<Role, String> overrides) {
        Map<Role, ColumnMatch> result = new EnumMap<>(Role.class);
        Set<Integer> usedColumns = new HashSet<>();
        for (Map.Entry<Role, String> e : overrides.entrySet()) {
            int col = resolveColumn(table, e.getValue());
            if (!usedColumns.add(col)) {
                throw new IllegalArgumentException("Column '" + table.headers().get(col)
                        + "' is mapped to more than one role in --map");
            }
            result.put(e.getKey(), new ColumnMatch(e.getKey(), col, table.headers().get(col), 1.0, "set with --map"));
        }

        int columns = table.headers().size();
        List<ColumnStats> stats = new ArrayList<>();
        for (int c = 0; c < columns; c++) {
            stats.add(ColumnStats.of(table, c));
        }

        record Candidate(Role role, int column, Score score) {
        }
        List<Candidate> candidates = new ArrayList<>();
        for (Role role : Role.values()) {
            if (result.containsKey(role)) {
                continue;
            }
            for (int c = 0; c < columns; c++) {
                if (usedColumns.contains(c)) {
                    continue;
                }
                String header = table.hasHeader() ? table.headers().get(c) : "";
                Score s = headerScore(role, header, stats.get(c)).max(contentScore(role, stats.get(c)));
                if (s.value >= MIN_CONFIDENCE) {
                    candidates.add(new Candidate(role, c, s));
                }
            }
        }
        // Highest score first; on a tie prefer the leftmost column, then the role order.
        candidates.sort((a, b) -> {
            int cmp = Double.compare(b.score.value, a.score.value);
            if (cmp != 0) {
                return cmp;
            }
            cmp = Integer.compare(a.column, b.column);
            return cmp != 0 ? cmp : Integer.compare(a.role.ordinal(), b.role.ordinal());
        });
        for (Candidate cand : candidates) {
            if (result.containsKey(cand.role) || usedColumns.contains(cand.column)) {
                continue;
            }
            usedColumns.add(cand.column);
            result.put(cand.role, new ColumnMatch(cand.role, cand.column, table.headers().get(cand.column),
                    Math.min(1.0, cand.score.value), cand.score.reason));
        }
        return new ColumnMapping(result);
    }

    /**
     * Finds a column by header: exact text, then ignoring case/accents/punctuation, then
     * "#3" (1-based position) or a spreadsheet letter like "C" when no header has that name.
     */
    public static int resolveColumn(Table table, String spec) {
        List<String> headers = table.headers();
        String s = spec.trim();
        int idx = headers.indexOf(s);
        if (idx >= 0) {
            return idx;
        }
        String norm = Text.normalize(s);
        for (int i = 0; i < headers.size(); i++) {
            if (!norm.isEmpty() && Text.normalize(headers.get(i)).equals(norm)) {
                return i;
            }
        }
        if (s.matches("#\\d+")) {
            int n = Integer.parseInt(s.substring(1)) - 1;
            if (n >= 0 && n < headers.size()) {
                return n;
            }
        }
        if (s.matches("[A-Za-z]{1,2}")) {
            int n = Text.columnIndex(s);
            if (n >= 0 && n < headers.size()) {
                return n;
            }
        }
        throw new IllegalArgumentException("Column '" + spec + "' not found. Available columns: "
                + String.join(", ", headers));
    }

    private static Score headerScore(Role role, String header, ColumnStats st) {
        String h = Text.normalize(header);
        if (h.isEmpty()) {
            return Score.NONE;
        }
        double best = 0;
        String bestSyn = null;
        for (String syn : role.synonyms()) {
            double v = matchScore(h, syn, 0.95, 0.85, 0.75);
            if (v + syn.length() * 1e-4 > best + (bestSyn == null ? 0 : bestSyn.length() * 1e-4)) {
                if (v > 0) {
                    best = v;
                    bestSyn = syn;
                }
            }
        }
        for (String syn : role.weakSynonyms()) {
            double v = matchScore(h, syn, 0.6, 0.5, 0);
            if (v > best) {
                best = v;
                bestSyn = syn;
            }
        }
        if (best == 0) {
            return Score.NONE;
        }
        // Tiny bonus for longer synonyms so "Mengeneinheit" is a unit rather than a quantity ("menge").
        best += Math.min(bestSyn.length(), 20) * 0.001;
        String reason = "header \"" + header + "\" matches \"" + bestSyn + "\"";
        ColumnStats.Fit fit = st.fit(role);
        if (fit == ColumnStats.Fit.GOOD) {
            return new Score(Math.min(1.0, best + 0.05), reason + ", " + st.describe(role));
        }
        if (fit == ColumnStats.Fit.BAD) {
            return new Score(best * 0.5, reason + ", but " + st.describe(role));
        }
        return new Score(best, reason);
    }

    private static double matchScore(String header, String syn, double exact, double word, double compound) {
        if (header.equals(syn)) {
            return exact;
        }
        if ((" " + header + " ").contains(" " + syn + " ")) {
            return word;
        }
        if (compound > 0 && syn.length() >= 5 && !syn.contains(" ") && header.replace(" ", "").contains(syn)) {
            return compound;
        }
        return 0;
    }

    private static Score contentScore(Role role, ColumnStats st) {
        if (st.nonEmpty == 0) {
            return Score.NONE;
        }
        switch (role) {
            case VALID_FROM:
                if (st.dateRatio >= 0.6) {
                    return new Score(0.5 + 0.2 * st.dateRatio, "content: " + pct(st.dateRatio) + " dates");
                }
                break;
            case UNIT:
                if (st.uomRatio >= 0.6) {
                    return new Score(0.5 + 0.2 * st.uomRatio, "content: " + pct(st.uomRatio) + " known units of measure");
                }
                break;
            case PRICE:
                if (st.numericRatio >= 0.8 && st.dateRatio < 0.5) {
                    return new Score(0.5 + 0.2 * st.decimalRatio * st.numericRatio,
                            "content: " + pct(st.numericRatio) + " numeric, " + pct(st.decimalRatio) + " with decimals");
                }
                break;
            case QUANTITY:
                if (st.numericRatio >= 0.8 && st.dateRatio < 0.5) {
                    return new Score(0.5 + 0.2 * (1 - st.decimalRatio) * st.numericRatio - (st.longIntegers ? 0.1 : 0),
                            "content: " + pct(st.numericRatio) + " numeric, " + pct(1 - st.decimalRatio) + " whole numbers");
                }
                break;
            case CODE:
                boolean numericCode = st.numericRatio > 0.5;
                if (st.uniqueRatio >= 0.9 && st.avgLength <= 25 && st.spaceRatio < 0.2 && st.dateRatio < 0.5
                        && st.uomRatio < 0.5 && (!numericCode || (st.decimalRatio == 0 && st.longIntegers))) {
                    return new Score(0.55 + 0.15 * st.uniqueRatio,
                            "content: " + pct(st.uniqueRatio) + " unique short codes");
                }
                break;
            case NAME:
                if (st.letterRatio >= 0.8 && st.numericRatio < 0.2 && st.uomRatio < 0.5) {
                    if (st.spaceRatio >= 0.3 || st.avgLength >= 12) {
                        return new Score(Math.min(0.7, 0.6 + 0.1 * st.spaceRatio),
                                "content: free text, average length " + Math.round(st.avgLength));
                    }
                    return new Score(0.4, "content: short text");
                }
                break;
            default:
                break;
        }
        return Score.NONE;
    }

    static String pct(double ratio) {
        return Math.round(ratio * 100) + "%";
    }
}
