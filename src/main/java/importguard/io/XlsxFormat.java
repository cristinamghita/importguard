package importguard.io;

import importguard.model.Table;

import java.io.IOException;

/** Reads the first worksheet of an Excel .xlsx/.xlsm workbook. */
public final class XlsxFormat implements TableFormat {

    @Override
    public String name() {
        return "XLSX";
    }

    @Override
    public Table read(SourceFile source, ReadOptions options) throws IOException {
        return TableBuilder.build(XlsxParser.parse(source.path()), options.header(), name(), null, null,
                "Excel workbook, first sheet");
    }
}
