package importguard.io;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TableFormatFactoryTest {

    private static final byte[] ZIP = {'P', 'K', 3, 4, 0, 0};
    private static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, 0, 0};

    private static TableFormat pick(String name, byte[] content) throws IOException {
        return TableFormatFactory.forSource(new SourceFile(Path.of(name), content));
    }

    private static TableFormat pick(String name, String content) throws IOException {
        return pick(name, content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void extensionDecidesFirst() throws Exception {
        assertEquals("CSV", assertInstanceOf(DelimitedTextFormat.class, pick("a.csv", "a,b")).name());
        assertEquals("TXT", pick("a.TXT", "a|b").name());
        assertEquals("TSV", pick("a.tsv", "a\tb").name());
        assertEquals("TSV", pick("a.tab", "a\tb").name());
        assertInstanceOf(XlsxFormat.class, pick("a.xlsx", "not really"));
        assertInstanceOf(XlsxFormat.class, pick("a.xlsm", ZIP));
        assertInstanceOf(JsonFormat.class, pick("a.json", "x"));
    }

    @Test
    void textExtensionsAreNeverSniffed() throws Exception {
        assertInstanceOf(DelimitedTextFormat.class, pick("a.csv", ZIP));
        assertInstanceOf(DelimitedTextFormat.class, pick("a.txt", "[1,2]"));
    }

    @Test
    void unknownExtensionIsSniffedByContent() throws Exception {
        assertInstanceOf(XlsxFormat.class, pick("export.dat", ZIP));
        assertInstanceOf(JsonFormat.class, pick("export", "  [{\"a\":1}]"));
        assertInstanceOf(JsonFormat.class, pick("export.out", "{\"a\":1}"));
        assertEquals("CSV", assertInstanceOf(DelimitedTextFormat.class, pick("export.dat", "a;b\n1;2")).name());
    }

    @Test
    void oldBinaryExcelIsRejected() {
        IOException byExt = assertThrows(IOException.class, () -> pick("a.xls", "whatever"));
        assertTrue(byExt.getMessage().startsWith("Old binary Excel files (.xls) are not supported."));
        assertThrows(IOException.class, () -> pick("a.dat", OLE2));
        assertThrows(IOException.class, () -> pick("a.csv", OLE2));
    }
}
