package importguard.io;

import importguard.model.Table;
import importguard.util.TextDecoder;

import java.util.List;

/** Reads delimited text (CSV, TXT, TSV). The delimiter comes from the options, the extension or detection. */
public final class DelimitedTextFormat implements TableFormat {

    private final String name;

    /** @param name "CSV", "TXT" or "TSV" */
    public DelimitedTextFormat(String name) {
        this.name = name;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Table read(SourceFile source, ReadOptions options) {
        TextDecoder.Decoded decoded = source.decoded();
        String text = decoded.text();
        char delimiter;
        String how;
        if (options.delimiter() != null) {
            delimiter = options.delimiter();
            how = "from rules";
        } else if (name.equals("TSV")) {
            delimiter = '\t';
            how = "from extension";
        } else {
            delimiter = CsvParser.detectDelimiter(text);
            how = "auto-detected";
        }
        List<RawRecord> records = CsvParser.parse(text, delimiter);
        return TableBuilder.build(records, options.header(), name, delimiter, decoded.encoding(),
                name + ", delimiter " + CsvParser.describe(delimiter) + " (" + how + "), encoding " + decoded.encoding());
    }
}
