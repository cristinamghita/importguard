package importguard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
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
    private static final int SAMPLE_ROWS = 1000;

    /** A detected (or overridden) column for a role. */
    public record Match(Role role, int column, String header, double confidence, String reason) {
    }

    /** The detection result. */
    public record Mapping(Map<Role, Match> matches) {
        public Optional<Match> get(Role role) {
            return Optional.ofNullable(matches.get(role));
        }

        public String header(Role role) {
            Match m = matches.get(role);
            return m == null ? null : m.header();
        }
    }

    private record Score(double value, String reason) {
        static final Score NONE = new Score(0, "");

        Score max(Score other) {
            return other.value > value ? other : this;
        }
    }

    private ColumnDetector() {
    }

    public static Mapping detect(Table table) {
        return detect(table, Map.of());
    }

    /**
     * @param overrides role -&gt; header text (from --map). The header is resolved with
     *                  {@link #resolveColumn(Table, String)}; overrides always win with confidence 1.0.
     */
    public static Mapping detect(Table table, Map<Role, String> overrides) {
        Map<Role, Match> result = new EnumMap<>(Role.class);
        Set<Integer> usedColumns = new HashSet<>();
        for (Map.Entry<Role, String> e : overrides.entrySet()) {
            int col = resolveColumn(table, e.getValue());
            if (!usedColumns.add(col)) {
                throw new IllegalArgumentException("Column '" + table.headers().get(col)
                        + "' is mapped to more than one role in --map");
            }
            result.put(e.getKey(), new Match(e.getKey(), col, table.headers().get(col), 1.0, "set with --map"));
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
            result.put(cand.role, new Match(cand.role, cand.column, table.headers().get(cand.column),
                    Math.min(1.0, cand.score.value), cand.score.reason));
        }
        return new Mapping(Collections.unmodifiableMap(result));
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
        String norm = Role.normalize(s);
        for (int i = 0; i < headers.size(); i++) {
            if (!norm.isEmpty() && Role.normalize(headers.get(i)).equals(norm)) {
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
            int n = XlsxReader.columnIndex(s);
            if (n >= 0 && n < headers.size()) {
                return n;
            }
        }
        throw new IllegalArgumentException("Column '" + spec + "' not found. Available columns: "
                + String.join(", ", headers));
    }

    private static Score headerScore(Role role, String header, ColumnStats st) {
        String h = Role.normalize(header);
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
        Fit fit = st.fit(role);
        if (fit == Fit.GOOD) {
            return new Score(Math.min(1.0, best + 0.05), reason + ", " + st.describe(role));
        }
        if (fit == Fit.BAD) {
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

    /**
     * Heuristic used when reading: the first row is a header unless it looks like data
     * (a cell that is a number, a date or a unit of measure) and none of its cells is a known synonym.
     */
    public static boolean looksLikeHeader(List<String> firstRow) {
        boolean synonym = false;
        boolean dataLike = false;
        for (String cell : firstRow) {
            String n = Role.normalize(cell);
            if (n.isEmpty()) {
                continue;
            }
            for (Role r : Role.values()) {
                if (r.synonyms().contains(n)) {
                    synonym = true;
                }
            }
            if (NumberParser.isNumber(cell) || Dates.isAnyDate(cell) || Role.isUnitOfMeasure(cell)) {
                dataLike = true;
            }
        }
        return synonym || !dataLike;
    }

    private static String pct(double ratio) {
        return Math.round(ratio * 100) + "%";
    }

    private enum Fit { GOOD, NEUTRAL, BAD }

    /** Value statistics for one column, computed on up to {@value #SAMPLE_ROWS} rows. */
    private static final class ColumnStats {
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
                case PRICE, QUANTITY -> "values " + pct(numericRatio) + " numeric";
                case UNIT -> "values " + pct(uomRatio) + " known units";
                case VALID_FROM -> "values " + pct(dateRatio) + " dates";
                case NAME -> "values " + pct(numericRatio) + " numeric";
                case CODE -> "average length " + Math.round(avgLength);
            };
        }
    }
}
