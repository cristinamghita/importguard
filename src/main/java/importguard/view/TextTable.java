package importguard.view;

import java.io.PrintStream;
import java.util.List;

/** Prints rows as left-aligned columns, indented by two spaces; the last column is not padded. */
final class TextTable {

    private TextTable() {
    }

    static void print(PrintStream out, List<String[]> lines) {
        int cols = lines.get(0).length;
        int[] w = new int[cols];
        for (String[] l : lines) {
            for (int c = 0; c < cols - 1; c++) {
                w[c] = Math.max(w[c], l[c].length());
            }
        }
        for (String[] l : lines) {
            StringBuilder sb = new StringBuilder("  ");
            for (int c = 0; c < cols - 1; c++) {
                sb.append(String.format("%-" + (w[c] + 2) + "s", l[c]));
            }
            sb.append(l[cols - 1]);
            out.println(sb.toString().stripTrailing());
        }
    }
}
