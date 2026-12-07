package importguard.model;

import java.util.List;

/**
 * A file read into memory, independent of its original format.
 *
 * @param headers   column names (generated as "Column 1", "Column 2", ... when the file has no header row)
 * @param rows      data rows, each with the row number a user would see in a spreadsheet
 * @param hasHeader whether the first row of the file was a header row
 * @param format    detected format, e.g. "CSV", "XLSX", "JSON"
 * @param delimiter delimiter for text formats, or null
 * @param encoding  detected encoding for text formats, or null
 * @param details   short human-readable description of how the file was read
 */
public record Table(List<String> headers, List<Row> rows, boolean hasHeader,
                    String format, Character delimiter, String encoding, String details) {

    /** One data row. Missing trailing cells are returned as empty strings. */
    public record Row(int number, List<String> cells) {
        public String get(int index) {
            if (index < 0 || index >= cells.size()) {
                return "";
            }
            String v = cells.get(index);
            return v == null ? "" : v;
        }
    }

    public int indexOf(String header) {
        return headers.indexOf(header);
    }
}
