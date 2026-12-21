package importguard.io;

import importguard.model.HeaderMode;

/**
 * How to read a file.
 *
 * @param delimiter forced delimiter for text files, or null to auto-detect
 * @param header    header handling
 */
public record ReadOptions(Character delimiter, HeaderMode header) {

    public static ReadOptions auto() {
        return new ReadOptions(null, HeaderMode.AUTO);
    }
}
