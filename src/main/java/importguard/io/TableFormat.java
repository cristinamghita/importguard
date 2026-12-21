package importguard.io;

import importguard.model.Table;

import java.io.IOException;

/**
 * Strategy for reading one file format into a {@link Table}.
 * Implementations are chosen by {@link TableFormatFactory}.
 */
public interface TableFormat {

    /** Short format name, e.g. "CSV", "XLSX", "JSON". */
    String name();

    Table read(SourceFile source, ReadOptions options) throws IOException;
}
