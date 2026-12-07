package importguard;

import java.util.ArrayList;
import java.util.List;

/**
 * Delimited text parsing (CSV, TSV, TXT) with RFC 4180 quoting: quoted fields may contain the
 * delimiter, line breaks and doubled quotes ("").
 */
public final class CsvReader {

    /** Candidate delimiters for auto-detection, in order of preference on a tie. */
    public static final char[] CANDIDATES = {',', ';', '\t', '|'};

    /** A parsed record together with its 1-based record number in the file. */
    public record Record(int number, List<String> cells) {
    }

    private CsvReader() {
    }

    /** Parses all records. Blank lines are skipped but still counted, so row numbers stay correct. */
    public static List<Record> parse(String text, char delimiter) {
        List<Record> records = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean quotedCell = false;
        int number = 1;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"' && cell.toString().isBlank()) {
                inQuotes = true;
                quotedCell = true;
                cell.setLength(0);
            } else if (c == delimiter) {
                cells.add(finish(cell, quotedCell));
                quotedCell = false;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') {
                    i++;
                }
                cells.add(finish(cell, quotedCell));
                quotedCell = false;
                addRecord(records, number, cells);
                cells = new ArrayList<>();
                number++;
            } else {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !cells.isEmpty() || quotedCell) {
            cells.add(finish(cell, quotedCell));
            addRecord(records, number, cells);
        }
        return records;
    }

    private static String finish(StringBuilder cell, boolean quoted) {
        String v = quoted ? cell.toString() : cell.toString().trim();
        cell.setLength(0);
        return v.trim();
    }

    private static void addRecord(List<Record> records, int number, List<String> cells) {
        boolean blank = cells.stream().allMatch(String::isEmpty);
        if (!blank) {
            records.add(new Record(number, cells));
        }
    }

    /**
     * Picks the delimiter that splits the first lines into the most consistent number of fields.
     * Delimiters inside quotes are ignored. Returns ',' if no candidate appears at all.
     */
    public static char detectDelimiter(String text) {
        List<int[]> lineCounts = new ArrayList<>();
        int[] counts = new int[CANDIDATES.length];
        boolean inQuotes = false;
        boolean lineHasContent = false;
        int limit = Math.min(text.length(), 256 * 1024);
        for (int i = 0; i < limit && lineCounts.size() < 50; i++) {
            char c = text.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes && (c == '\n' || c == '\r')) {
                if (lineHasContent) {
                    lineCounts.add(counts);
                }
                counts = new int[CANDIDATES.length];
                lineHasContent = false;
            } else if (!inQuotes) {
                for (int k = 0; k < CANDIDATES.length; k++) {
                    if (c == CANDIDATES[k]) {
                        counts[k]++;
                    }
                }
            }
            if (!Character.isWhitespace(c)) {
                lineHasContent = true;
            }
        }
        if (lineHasContent && lineCounts.size() < 50) {
            lineCounts.add(counts);
        }
        char best = ',';
        double bestScore = 0;
        int bestMode = 0;
        for (int k = 0; k < CANDIDATES.length; k++) {
            int mode = mode(lineCounts, k);
            if (mode == 0) {
                continue;
            }
            int consistent = 0;
            for (int[] lc : lineCounts) {
                if (lc[k] == mode) {
                    consistent++;
                }
            }
            double score = (double) consistent / lineCounts.size();
            if (score > bestScore + 1e-9 || (Math.abs(score - bestScore) < 1e-9 && mode > bestMode)) {
                best = CANDIDATES[k];
                bestScore = score;
                bestMode = mode;
            }
        }
        return best;
    }

    private static int mode(List<int[]> lineCounts, int k) {
        java.util.Map<Integer, Integer> freq = new java.util.HashMap<>();
        int mode = 0;
        int modeFreq = 0;
        for (int[] lc : lineCounts) {
            int f = freq.merge(lc[k], 1, Integer::sum);
            if (f > modeFreq || (f == modeFreq && lc[k] > mode)) {
                mode = lc[k];
                modeFreq = f;
            }
        }
        return mode;
    }

    public static String describe(char delimiter) {
        return switch (delimiter) {
            case '\t' -> "tab";
            case ',' -> "','";
            case ';' -> "';'";
            case '|' -> "'|'";
            default -> "'" + delimiter + "'";
        };
    }
}
