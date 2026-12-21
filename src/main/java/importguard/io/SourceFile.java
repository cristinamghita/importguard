package importguard.io;

import importguard.util.TextDecoder;

import java.nio.file.Path;
import java.util.Locale;

/** A file loaded into memory, with its lower-case extension and a lazily decoded text view. */
public final class SourceFile {

    private final Path path;
    private final byte[] bytes;
    private final String extension;
    private TextDecoder.Decoded decoded;

    public SourceFile(Path path, byte[] bytes) {
        this.path = path;
        this.bytes = bytes;
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        this.extension = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : "";
    }

    public Path path() {
        return path;
    }

    public byte[] bytes() {
        return bytes;
    }

    /** Lower-case extension without the dot, or "" when there is none. */
    public String extension() {
        return extension;
    }

    /** The content decoded as text (encoding detected once and cached). */
    public TextDecoder.Decoded decoded() {
        if (decoded == null) {
            decoded = TextDecoder.decode(bytes);
        }
        return decoded;
    }

    public boolean hasTextExtension() {
        return extension.equals("csv") || extension.equals("txt") || extension.equals("tsv") || extension.equals("tab");
    }

    public boolean isZip() {
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
    }

    /** OLE2 compound document signature, used by old binary .xls files. */
    public boolean isOle2() {
        return bytes.length >= 4 && (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;
    }
}
