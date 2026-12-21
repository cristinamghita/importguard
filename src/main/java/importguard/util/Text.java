package importguard.util;

import java.text.Normalizer;
import java.util.Locale;

/** String helpers shared by detection, validation and the views. */
public final class Text {

    private Text() {
    }

    /**
     * Lower case, accents removed (ß becomes ss), camelCase split, every run of non-alphanumeric
     * characters turned into a single space. "Art.-Nr." becomes "art nr", "Gültig ab" becomes "gultig ab".
     */
    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("ß", "ss").replace("²", "2").replace("³", "3");
        t = t.replaceAll("([a-z])([A-Z][a-z])", "$1 $2");
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** Normalized, without spaces, upper case: "Stk." and "STK" both become "STK". */
    public static String loose(String s) {
        return normalize(s).replace(" ", "").toUpperCase(Locale.ROOT);
    }

    /** Quotes a value for CSV output when it contains a comma, quote or line break. */
    public static String csvEscape(String v) {
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    /** Converts a spreadsheet column reference to a 0-based index: "A1" -> 0, "AB12" -> 27. */
    public static int columnIndex(String ref) {
        int col = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = Character.toUpperCase(ref.charAt(i));
            if (ch < 'A' || ch > 'Z') {
                break;
            }
            col = col * 26 + (ch - 'A' + 1);
        }
        return col - 1;
    }
}
