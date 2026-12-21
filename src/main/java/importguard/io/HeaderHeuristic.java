package importguard.io;

import importguard.model.Role;
import importguard.util.Dates;
import importguard.util.NumberParser;
import importguard.util.Text;

import java.util.List;

/** Decides whether the first row of a file is a header row. */
public final class HeaderHeuristic {

    private HeaderHeuristic() {
    }

    /**
     * The first row is a header unless it looks like data (a cell that is a number, a date or a
     * unit of measure) and none of its cells is a known header synonym.
     */
    public static boolean looksLikeHeader(List<String> firstRow) {
        boolean synonym = false;
        boolean dataLike = false;
        for (String cell : firstRow) {
            String n = Text.normalize(cell);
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
}
