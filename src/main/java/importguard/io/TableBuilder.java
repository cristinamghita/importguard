package importguard.io;

import importguard.model.HeaderMode;
import importguard.model.Table;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Turns raw records into a {@link Table}: decides whether the first record is a header,
 * fills in missing header names ("Column 1", ...) and makes duplicate headers unique ("Name (2)").
 */
final class TableBuilder {

    private TableBuilder() {
    }

    static Table build(List<RawRecord> records, HeaderMode mode, String format,
                       Character delimiter, String encoding, String details) {
        if (records.isEmpty()) {
            return new Table(List.of(), List.of(), true, format, delimiter, encoding, details + ", empty file");
        }
        List<String> first = records.get(0).cells();
        boolean hasHeader = switch (mode) {
            case YES -> true;
            case NO -> false;
            case AUTO -> HeaderHeuristic.looksLikeHeader(first);
        };
        int width = records.stream().mapToInt(r -> r.cells().size()).max().orElse(0);
        List<String> headers = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < (hasHeader ? Math.max(first.size(), 1) : width); i++) {
            String h = hasHeader && i < first.size() ? first.get(i).trim() : "";
            if (h.isEmpty()) {
                h = "Column " + (i + 1);
            }
            String unique = h;
            for (int k = 2; !seen.add(unique); k++) {
                unique = h + " (" + k + ")";
            }
            headers.add(unique);
        }
        List<Table.Row> rows = new ArrayList<>();
        for (int i = hasHeader ? 1 : 0; i < records.size(); i++) {
            rows.add(new Table.Row(records.get(i).number(), records.get(i).cells()));
        }
        String headerInfo = hasHeader ? "header row: yes" : "header row: no (columns named Column 1, Column 2, ...)";
        return new Table(List.copyOf(headers), rows, hasHeader, format, delimiter, encoding, details + ", " + headerInfo);
    }
}
