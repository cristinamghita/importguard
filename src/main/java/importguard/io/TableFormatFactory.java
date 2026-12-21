package importguard.io;

import java.io.IOException;

/**
 * Factory that picks the {@link TableFormat} strategy for a file: by extension first
 * (.csv .txt .tsv .tab .xlsx .xlsm .json), otherwise by sniffing the content
 * (zip signature = xlsx, leading [ or { = JSON, anything else = delimited text).
 */
public final class TableFormatFactory {

    private TableFormatFactory() {
    }

    public static TableFormat forSource(SourceFile source) throws IOException {
        String ext = source.extension();
        if (ext.equals("xls") || source.isOle2()) {
            throw new IOException("Old binary Excel files (.xls) are not supported. "
                    + "Open the file in Excel and save it as .xlsx (Excel Workbook) or as CSV UTF-8.");
        }
        if (ext.equals("xlsx") || ext.equals("xlsm") || (!source.hasTextExtension() && source.isZip())) {
            return new XlsxFormat();
        }
        if (ext.equals("json") || (!source.hasTextExtension() && looksLikeJson(source))) {
            return new JsonFormat();
        }
        return new DelimitedTextFormat(switch (ext) {
            case "tsv", "tab" -> "TSV";
            case "txt" -> "TXT";
            default -> "CSV";
        });
    }

    private static boolean looksLikeJson(SourceFile source) {
        String trimmed = source.decoded().text().stripLeading();
        return trimmed.startsWith("[") || trimmed.startsWith("{");
    }
}
