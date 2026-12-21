package importguard.io;

import java.util.List;

/** A parsed record (row of cells) together with its 1-based record number in the file. */
public record RawRecord(int number, List<String> cells) {
}
