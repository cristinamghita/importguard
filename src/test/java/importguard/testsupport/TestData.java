package importguard.testsupport;

import importguard.model.Issue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Shared fixtures and assertions for tests in all packages. */
public final class TestData {

    public static final String PRODUCTS_CSV = """
            product_code,name,price,quantity,unit,valid_from
            P-1040,Hex bolt M8,0.35,1200,PCE,2025-01-01
            P-1041,Steel washer,0.08,5000,PCE,2025-01-01
            P-1042,Copper pipe 15mm,12.90,80,MTR,2025-02-15
            P-1042,Copper pipe 22mm,18.40,45,MTR,2025-02-15
            P-1043,,4.50,200,PCE,2025-03-01
            P-1044,Cable tie 200mm,-0.02,900,PCE,2025-03-01
            P-1045,Wood screw 4x40,0.11,3000,BOX,15/03/2025
            """;

    public static final String PRODUCTS_RULES = """
            # example rules
            delimiter=,
            required=product_code,name,price
            unique=product_code
            number.price=positive
            number.quantity=nonNegative
            date.valid_from=yyyy-MM-dd
            allowed.unit=PCE,MTR,KGM
            """;

    private TestData() {
    }

    public static void assertIssue(Issue issue, int row, String column, String messageStart) {
        assertEquals(row, issue.row(), issue.toString());
        assertEquals(column, issue.column(), issue.toString());
        assertTrue(issue.message().startsWith(messageStart), "Expected '" + messageStart + "' in " + issue);
    }
}
