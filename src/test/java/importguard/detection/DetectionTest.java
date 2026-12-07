package importguard.detection;

import importguard.config.DefaultRulesFactory;
import importguard.io.ReadOptions;
import importguard.io.TableReader;
import importguard.model.ColumnMapping;
import importguard.model.Issue;
import importguard.model.Role;
import importguard.model.Table;
import importguard.testsupport.TestData;
import importguard.testsupport.XlsxTestWriter;
import importguard.validation.RoleCoverageCheck;
import importguard.validation.Validator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static importguard.testsupport.TestData.assertIssue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DetectionTest {

    @TempDir
    Path dir;

    private Path write(String name, String content) throws Exception {
        Path p = dir.resolve(name);
        Files.writeString(p, content, StandardCharsets.UTF_8);
        return p;
    }

    private static List<Issue> autoValidate(Table table, ColumnMapping mapping) {
        List<Issue> issues = new java.util.ArrayList<>(RoleCoverageCheck.missingRoles(table, mapping));
        issues.addAll(Validator.validate(table, DefaultRulesFactory.create(table, mapping)));
        return issues;
    }

    @Test
    void originalExampleInAutoModeDetectsAllRolesAndFindsTheSameErrors() throws Exception {
        Table table = TableReader.read(write("products.csv", TestData.PRODUCTS_CSV), ReadOptions.auto());
        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("product_code", m.header(Role.CODE));
        assertEquals("name", m.header(Role.NAME));
        assertEquals("price", m.header(Role.PRICE));
        assertEquals("quantity", m.header(Role.QUANTITY));
        assertEquals("unit", m.header(Role.UNIT));
        assertEquals("valid_from", m.header(Role.VALID_FROM));

        List<Issue> errors = autoValidate(table, m).stream().filter(Issue::isError).toList();
        assertEquals(4, errors.size(), errors.toString());
        assertIssue(errors.get(0), 5, "product_code", "Duplicate value");
        assertIssue(errors.get(1), 6, "name", "Required value is missing");
        assertIssue(errors.get(2), 7, "price", "Must be positive");
        assertIssue(errors.get(3), 8, "valid_from", "'15/03/2025' is not a valid yyyy-MM-dd date");
    }

    @Test
    void semicolonFileWithGermanHeadersAndDecimalCommas() throws Exception {
        String csv = """
                Artikelnummer;Bezeichnung;Preis netto;Menge;ME;Gültig ab
                A-1;Sechskantschraube M8;0,35;1200;Stk;01.01.2025
                A-2;Unterlegscheibe;1.250,00;5000;Stk;01.01.2025
                A-3;Kupferrohr 15 mm;12,90;80;m;15.02.2025
                A-4;Kabelbinder;0,00;-3;Stk;31.02.2025
                """;
        Table table = TableReader.read(write("artikel.csv", csv), ReadOptions.auto());
        assertEquals(Character.valueOf(';'), table.delimiter());
        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("Artikelnummer", m.header(Role.CODE));
        assertEquals("Bezeichnung", m.header(Role.NAME));
        assertEquals("Preis netto", m.header(Role.PRICE));
        assertEquals("Menge", m.header(Role.QUANTITY));
        assertEquals("ME", m.header(Role.UNIT));
        assertEquals("Gültig ab", m.header(Role.VALID_FROM));

        List<Issue> issues = autoValidate(table, m);
        assertEquals(3, issues.size(), issues.toString());
        assertIssue(issues.get(0), 5, "Preis netto", "Must be positive ('0,00')");
        assertIssue(issues.get(1), 5, "Menge", "Must not be negative");
        assertIssue(issues.get(2), 5, "Gültig ab", "'31.02.2025' is not a valid dd.MM.yyyy date");
    }

    @Test
    void windows1252FileIsDecoded() throws Exception {
        String csv = "Artikelnummer;Bezeichnung;Stückpreis;Einheit\r\nA-1;Dübel Ø 8 mm;0,05;Stk\r\nA-2;Größe XL Schürze;12,50;Stk\r\n";
        Path p = dir.resolve("win.csv");
        Files.write(p, csv.getBytes(Charset.forName("windows-1252")));
        Table table = TableReader.read(p, ReadOptions.auto());
        assertEquals("Windows-1252", table.encoding());
        assertEquals("Stückpreis", table.headers().get(2));
        assertEquals("Dübel Ø 8 mm", table.rows().get(0).get(1));
        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("Stückpreis", m.header(Role.PRICE));
        assertEquals("Einheit", m.header(Role.UNIT));
        assertTrue(autoValidate(table, m).isEmpty());
    }

    @Test
    void utf8BomIsStripped() throws Exception {
        Path p = dir.resolve("bom.csv");
        Files.write(p, ("\uFEFFcode,name,price\nA,B,1\n").getBytes(StandardCharsets.UTF_8));
        Table table = TableReader.read(p, ReadOptions.auto());
        assertEquals("UTF-8 (BOM)", table.encoding());
        assertEquals("code", table.headers().get(0));
    }

    @Test
    void fileWithoutHeaderIsDetectedByContent() throws Exception {
        String csv = """
                P-1040|Hex bolt M8 zinc plated|0.35|1200|PCE|2025-01-01
                P-1041|Steel washer DIN 125|0.08|5000|PCE|2025-01-01
                P-1042|Copper pipe 15mm|12.90|80|MTR|2025-02-15
                P-1043|Copper pipe 22mm|18.40|45|MTR|2025-02-15
                P-1044|Cable tie 200mm black|0.02|900|KGM|2025-03-01
                """;
        Table table = TableReader.read(write("noheader.txt", csv), ReadOptions.auto());
        assertFalse(table.hasHeader());
        assertEquals(Character.valueOf('|'), table.delimiter());
        assertEquals(5, table.rows().size());
        assertEquals(1, table.rows().get(0).number());
        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("Column 1", m.header(Role.CODE));
        assertEquals("Column 2", m.header(Role.NAME));
        assertEquals("Column 3", m.header(Role.PRICE));
        assertEquals("Column 4", m.header(Role.QUANTITY));
        assertEquals("Column 5", m.header(Role.UNIT));
        assertEquals("Column 6", m.header(Role.VALID_FROM));
        m.matches().values().forEach(x -> assertTrue(x.reason().startsWith("content"), x.toString()));
    }

    @Test
    void meaninglessHeadersFallBackToContent() throws Exception {
        String csv = """
                f1,f2,f3,f4
                Hex bolt M8 zinc,0.35,PCE,P-1040
                Steel washer large,0.08,PCE,P-1041
                Copper pipe 15mm,12.90,MTR,P-1042
                """;
        Table table = TableReader.read(write("generic.csv", csv), ReadOptions.auto());
        assertTrue(table.hasHeader());
        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("f4", m.header(Role.CODE));
        assertEquals("f1", m.header(Role.NAME));
        assertEquals("f2", m.header(Role.PRICE));
        assertEquals("f3", m.header(Role.UNIT));
    }

    @Test
    void xlsxFileIsReadWithSharedStringsNumbersAndDates() throws Exception {
        Path p = dir.resolve("products.xlsx");
        XlsxTestWriter.write(p, XlsxTestWriter.exampleRows());
        Table table = TableReader.read(p, ReadOptions.auto());
        assertEquals("XLSX", table.format());
        assertEquals(List.of("Item No.", "Description", "Unit Price", "UoM", "Qty on hand", "Effective date"), table.headers());
        assertEquals("7.85", table.rows().get(0).get(2));
        assertEquals("120", table.rows().get(0).get(4));
        assertEquals("2025-01-01", table.rows().get(0).get(5));
        assertEquals(2, table.rows().get(0).number());

        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("Item No.", m.header(Role.CODE));
        assertEquals("Description", m.header(Role.NAME));
        assertEquals("Unit Price", m.header(Role.PRICE));
        assertEquals("UoM", m.header(Role.UNIT));
        assertEquals("Qty on hand", m.header(Role.QUANTITY));
        assertEquals("Effective date", m.header(Role.VALID_FROM));

        List<Issue> issues = autoValidate(table, m);
        assertEquals(3, issues.size(), issues.toString());
        assertIssue(issues.get(0), 5, "Qty on hand", "Must not be negative");
        assertIssue(issues.get(1), 6, "Unit Price", "Must be positive");
        assertIssue(issues.get(2), 7, "Item No.", "Duplicate value 'X-500'");
    }

    @Test
    void jsonArrayIsRead() throws Exception {
        String json = """
                [{"sku":"J-1","description":"LED bulb","unitPrice":2.49,"uom":"PCE"},
                 {"sku":"J-2","description":"Cord","unitPrice":"1,99","uom":"Stk.","extra":{"a":1}}]
                """;
        Table table = TableReader.read(write("p.json", json), ReadOptions.auto());
        assertEquals("JSON", table.format());
        assertEquals(List.of("sku", "description", "unitPrice", "uom", "extra"), table.headers());
        ColumnMapping m = ColumnDetector.detect(table);
        assertEquals("sku", m.header(Role.CODE));
        assertEquals("unitPrice", m.header(Role.PRICE));
        assertEquals("uom", m.header(Role.UNIT));
        assertTrue(autoValidate(table, m).isEmpty(), autoValidate(table, m).toString());
    }

    @Test
    void mapOverrideWins() throws Exception {
        String csv = """
                Code;Name;Preis;Aktionspreis;Einheit
                A-1;Schraube;0,42;0,35;Stk
                A-2;Mutter;0,12;0,10;Stk
                """;
        Table table = TableReader.read(write("map.csv", csv), ReadOptions.auto());
        ColumnMapping auto = ColumnDetector.detect(table);
        assertEquals("Preis", auto.header(Role.PRICE));

        ColumnMapping m = ColumnDetector.detect(table, Map.of(Role.PRICE, "AKTIONSPREIS"));
        assertEquals("Aktionspreis", m.header(Role.PRICE));
        assertEquals(1.0, m.get(Role.PRICE).orElseThrow().confidence());
        assertEquals("set with --map", m.get(Role.PRICE).orElseThrow().reason());

        assertThrows(IllegalArgumentException.class, () -> ColumnDetector.detect(table, Map.of(Role.PRICE, "Nope")));
    }

    @Test
    void quotedFieldsWithDelimitersAndNewlines() throws Exception {
        String csv = "code;name;price\nA;\"Bolt; zinc \"\"M8\"\"\";\"1,50\"\nB;\"Two\nlines\";2\n";
        Table table = TableReader.read(write("q.csv", csv), ReadOptions.auto());
        assertEquals(Character.valueOf(';'), table.delimiter());
        assertEquals("Bolt; zinc \"M8\"", table.rows().get(0).get(1));
        assertEquals("1,50", table.rows().get(0).get(2));
        assertEquals("Two\nlines", table.rows().get(1).get(1));
    }

    @Test
    void oldXlsIsRejectedWithAClearMessage() throws Exception {
        Path p = dir.resolve("old.xls");
        Files.write(p, new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, 0, 0});
        Exception e = assertThrows(java.io.IOException.class, () -> TableReader.read(p, ReadOptions.auto()));
        assertTrue(e.getMessage().contains("save it as .xlsx"));
    }

    @Test
    void xlsxIsSniffedWithoutExtension() throws Exception {
        Path p = dir.resolve("export.dat");
        XlsxTestWriter.write(p, List.of(List.of("code", "name", "price"), List.of("A", "B", LocalDate.of(2025, 1, 1))));
        assertEquals("XLSX", TableReader.read(p, ReadOptions.auto()).format());
    }
}
