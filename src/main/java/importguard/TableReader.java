package importguard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads any supported file into a {@link Table}.
 * The format comes from the extension (.csv, .txt, .tsv, .xlsx, .xlsm, .json); unknown extensions
 * are sniffed from the content (zip signature = xlsx, leading [ or { = JSON, otherwise delimited text).
 */
public final class TableReader {

    /** Whether the first row is a header. */
    public enum HeaderMode { AUTO, YES, NO }

    /**
     * @param delimiter forced delimiter for text files, or null to auto-detect
     * @param header    header handling
     */
    public record Options(Character delimiter, HeaderMode header) {
        public static Options auto() {
            return new Options(null, HeaderMode.AUTO);
        }
    }

    private TableReader() {
    }

    public static Table read(Path file, Options options) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException(file.toString());
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
        byte[] bytes = Files.readAllBytes(file);

        if (ext.equals("xls") || isOle2(bytes)) {
            throw new IOException("Old binary Excel files (.xls) are not supported. "
                    + "Open the file in Excel and save it as .xlsx (Excel Workbook) or as CSV UTF-8.");
        }
        if (ext.equals("xlsx") || ext.equals("xlsm") || (!isTextExtension(ext) && isZip(bytes))) {
            List<CsvReader.Record> records = XlsxReader.read(file);
            return build(records, options.header(), "XLSX", null, null, "Excel workbook, first sheet");
        }

        TextDecoder.Decoded decoded = TextDecoder.decode(bytes);
        String text = decoded.text();
        String trimmed = text.stripLeading();
        if (ext.equals("json") || (!isTextExtension(ext) && (trimmed.startsWith("[") || trimmed.startsWith("{")))) {
            JsonReader.Result json = JsonReader.read(text);
            List<Table.Row> rows = new ArrayList<>();
            for (CsvReader.Record r : json.rows()) {
                rows.add(new Table.Row(r.number(), r.cells()));
            }
            return new Table(json.headers(), rows, true, "JSON", null, decoded.encoding(),
                    "JSON array of objects, encoding " + decoded.encoding());
        }

        char delimiter;
        String how;
        if (options.delimiter() != null) {
            delimiter = options.delimiter();
            how = "from rules";
        } else if (ext.equals("tsv") || ext.equals("tab")) {
            delimiter = '\t';
            how = "from extension";
        } else {
            delimiter = CsvReader.detectDelimiter(text);
            how = "auto-detected";
        }
        String format = switch (ext) {
            case "tsv", "tab" -> "TSV";
            case "txt" -> "TXT";
            default -> "CSV";
        };
        List<CsvReader.Record> records = CsvReader.parse(text, delimiter);
        return build(records, options.header(), format, delimiter, decoded.encoding(),
                format + ", delimiter " + CsvReader.describe(delimiter) + " (" + how + "), encoding " + decoded.encoding());
    }

    private static Table build(List<CsvReader.Record> records, HeaderMode mode, String format,
                               Character delimiter, String encoding, String details) {
        if (records.isEmpty()) {
            return new Table(List.of(), List.of(), true, format, delimiter, encoding, details + ", empty file");
        }
        List<String> first = records.get(0).cells();
        boolean hasHeader = switch (mode) {
            case YES -> true;
            case NO -> false;
            case AUTO -> ColumnDetector.looksLikeHeader(first);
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

    private static boolean isTextExtension(String ext) {
        return ext.equals("csv") || ext.equals("txt") || ext.equals("tsv") || ext.equals("tab");
    }

    private static boolean isZip(byte[] b) {
        return b.length >= 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
    }

    private static boolean isOle2(byte[] b) {
        return b.length >= 4 && (b[0] & 0xFF) == 0xD0 && (b[1] & 0xFF) == 0xCF && (b[2] & 0xFF) == 0x11 && (b[3] & 0xFF) == 0xE0;
    }
}
