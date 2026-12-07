package importguard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidatorTest {

    static final String PRODUCTS_CSV = """
            product_code,name,price,quantity,unit,valid_from
            P-1040,Hex bolt M8,0.35,1200,PCE,2025-01-01
            P-1041,Steel washer,0.08,5000,PCE,2025-01-01
            P-1042,Copper pipe 15mm,12.90,80,MTR,2025-02-15
            P-1042,Copper pipe 22mm,18.40,45,MTR,2025-02-15
            P-1043,,4.50,200,PCE,2025-03-01
            P-1044,Cable tie 200mm,-0.02,900,PCE,2025-03-01
            P-1045,Wood screw 4x40,0.11,3000,BOX,15/03/2025
            """;

    static final String PRODUCTS_RULES = """
            # example rules
            delimiter=,
            required=product_code,name,price
            unique=product_code
            number.price=positive
            number.quantity=nonNegative
            date.valid_from=yyyy-MM-dd
            allowed.unit=PCE,MTR,KGM
            """;

    @TempDir
    Path dir;

    private Path write(String name, String content) throws Exception {
        Path p = dir.resolve(name);
        Files.writeString(p, content, StandardCharsets.UTF_8);
        return p;
    }

    @Test
    void originalExampleFindsTheFiveIssues() throws Exception {
        Config config = Config.parse(PRODUCTS_RULES);
        Table table = TableReader.read(write("products.csv", PRODUCTS_CSV),
                new TableReader.Options(config.delimiter(), config.header()));
        List<Issue> issues = Validator.validate(table, config);

        assertEquals(5, issues.size(), issues.toString());
        assertIssue(issues.get(0), 5, "product_code", "Duplicate value 'P-1042'");
        assertIssue(issues.get(1), 6, "name", "Required value is missing");
        assertIssue(issues.get(2), 7, "price", "Must be positive");
        assertIssue(issues.get(3), 8, "unit", "'BOX' is not an allowed value");
        assertIssue(issues.get(4), 8, "valid_from", "'15/03/2025' is not a valid yyyy-MM-dd date");
        assertTrue(issues.stream().allMatch(Issue::isError));
    }

    @Test
    void cleanFileHasNoIssues() throws Exception {
        Config config = Config.parse(PRODUCTS_RULES);
        String clean = """
                product_code,name,price,quantity,unit,valid_from
                P-1,Bolt,0.35,10,PCE,2025-01-01
                P-2,Nut,0.10,0,KGM,2024-02-29
                """;
        Table table = TableReader.read(write("clean.csv", clean), new TableReader.Options(config.delimiter(), config.header()));
        assertTrue(Validator.validate(table, config).isEmpty());
    }

    @Test
    void impossibleDateIsRejectedAndMissingColumnIsReported() throws Exception {
        Config config = Config.parse("required=code,name\ndate.valid_from=yyyy-MM-dd\n");
        Table table = TableReader.read(write("d.csv", "code,valid_from\nA,2025-02-30\n"), TableReader.Options.auto());
        List<Issue> issues = Validator.validate(table, config);
        assertEquals(2, issues.size(), issues.toString());
        assertIssue(issues.get(0), 1, "name", "Column not found");
        assertIssue(issues.get(1), 2, "valid_from", "'2025-02-30' is not a valid");
    }

    @Test
    void rulesFileRejectsUnknownKeys() {
        IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> Config.parse("requird=a\n"));
        assertTrue(e.getMessage().contains("line 1"));
    }

    @Test
    void numberParserHandlesDecimalCommasAndThousands() {
        assertEquals("12.90", NumberParser.parse("12,90").toPlainString());
        assertEquals("12.90", NumberParser.parse("12.90").toPlainString());
        assertEquals("1234.56", NumberParser.parse("1.234,56").toPlainString());
        assertEquals("1234.56", NumberParser.parse("1,234.56").toPlainString());
        assertEquals("1234.56", NumberParser.parse("1 234,56").toPlainString());
        assertEquals("12.90", NumberParser.parse("12,90 €").toPlainString());
        assertEquals("-0.02", NumberParser.parse("-0.02").toPlainString());
        assertNull(NumberParser.parse("15.03.2025"));
        assertNull(NumberParser.parse("abc"));
        assertNull(NumberParser.parse(""));
        assertNotNull(NumberParser.parse("1200"));
        assertFalse(NumberParser.looksDecimal("1200"));
        assertTrue(NumberParser.looksDecimal("12,90"));
    }

    @Test
    void suggestedRulesRoundTrip() {
        Config c = new Config().delimiter(';');
        c.required().add("Preis netto");
        c.numbers().put("Preis netto", "positive");
        c.warnAllowed().put("ME", List.of("STK", "KG"));
        Config back = Config.parse(c.toRulesText("test"));
        assertEquals(';', back.delimiter());
        assertEquals(List.of("Preis netto"), back.required());
        assertEquals("positive", back.numbers().get("Preis netto"));
        assertEquals(List.of("STK", "KG"), back.warnAllowed().get("ME"));
    }

    static void assertIssue(Issue issue, int row, String column, String messageStart) {
        assertEquals(row, issue.row(), issue.toString());
        assertEquals(column, issue.column(), issue.toString());
        assertTrue(issue.message().startsWith(messageStart), "Expected '" + messageStart + "' in " + issue);
    }
}
