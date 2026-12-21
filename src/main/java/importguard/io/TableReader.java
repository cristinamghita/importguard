package importguard.io;

import importguard.model.Table;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Facade for reading any supported file into a {@link Table}: loads the bytes, asks
 * {@link TableFormatFactory} for the right {@link TableFormat} strategy and delegates to it.
 */
public final class TableReader {

    private TableReader() {
    }

    public static Table read(Path file, ReadOptions options) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException(file.toString());
        }
        SourceFile source = new SourceFile(file, Files.readAllBytes(file));
        return TableFormatFactory.forSource(source).read(source, options);
    }
}
