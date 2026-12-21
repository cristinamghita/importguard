package importguard.validation;

import importguard.config.Config;
import importguard.model.Issue;
import importguard.model.Table;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static importguard.testsupport.TestData.assertIssue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each rule in isolation, run through a single-rule {@link Validator}. */
class ValidationRulesTest {

    /** Builds a CSV-like table: first array = headers, the rest = rows numbered from 2. */
    private static Table table(String[] headers, String[]... rows) {
        List<Table.Row> list = new ArrayList<>();
        for (int i = 0; i < rows.length; i++) {
            list.add(new Table.Row(i + 2, Arrays.asList(rows[i])));
        }
        return new Table(List.of(headers), list, true, "CSV", ',', "UTF-8", "test");
    }

    private static List<Issue> run(ValidationRule rule, Table table) {
        return new Validator(List.of(rule)).validate(table);
    }

    private static final String[] H = {"code", "price", "date", "unit"};

    @Test
    void requiredRuleReportsBlanksWithSeverity() {
        Table t = table(H, new String[]{"A", "1", "", ""}, new String[]{"  ", "1", "", ""});
        List<Issue> errors = run(new RequiredRule("code", Issue.Severity.ERROR), t);
        assertEquals(1, errors.size());
        assertIssue(errors.get(0), 3, "code", "Required value is missing");
        assertTrue(errors.get(0).isError());

        List<Issue> warnings = run(new RequiredRule("unit", Issue.Severity.WARNING), t);
        assertEquals(2, warnings.size());
        assertIssue(warnings.get(0), 2, "unit", "Value is missing");
        assertTrue(warnings.stream().noneMatch(Issue::isError));
    }

    @Test
    void uniqueRulePointsToFirstOccurrence() {
        Table t = table(H, new String[]{"A"}, new String[]{"B"}, new String[]{" A "});
        List<Issue> issues = run(new UniqueRule("code"), t);
        assertEquals(1, issues.size());
        assertEquals("Duplicate value 'A' (first seen in row 2)", issues.get(0).message());
        assertEquals(4, issues.get(0).row());
    }

    @Test
    void numberRuleHonoursConstraint() {
        Table t = table(H, new String[]{"A", "0"}, new String[]{"B", "-1,5"}, new String[]{"C", "abc"}, new String[]{"D", ""});
        List<Issue> positive = run(new NumberRule("price", NumberRule.Constraint.POSITIVE), t);
        assertEquals(3, positive.size(), positive.toString());
        assertEquals("Must be positive ('0')", positive.get(0).message());
        assertEquals("Must be positive ('-1,5')", positive.get(1).message());
        assertEquals("'abc' is not a number", positive.get(2).message());

        List<Issue> nonNegative = run(new NumberRule("price", NumberRule.Constraint.NON_NEGATIVE), t);
        assertEquals(List.of("Must not be negative ('-1,5')", "'abc' is not a number"),
                nonNegative.stream().map(Issue::message).toList());

        assertEquals(1, run(new NumberRule("price", NumberRule.Constraint.ANY), t).size());
        assertEquals(NumberRule.Constraint.NON_NEGATIVE, NumberRule.Constraint.parse("nonNegative"));
        assertThrows(IllegalArgumentException.class, () -> NumberRule.Constraint.parse("big"));
    }

    @Test
    void dateRuleIsStrict() {
        Table t = table(H, new String[]{"A", "1", "2024-02-29"}, new String[]{"B", "1", "2025-02-29"},
                new String[]{"C", "1", "2025-13-01"}, new String[]{"D", "1", "01.01.2025"});
        List<Issue> issues = run(new DateRule("date", "yyyy-MM-dd"), t);
        assertEquals(List.of(3, 4, 5), issues.stream().map(Issue::row).toList());
        assertEquals("'2025-02-29' is not a valid yyyy-MM-dd date", issues.get(0).message());
    }

    @Test
    void allowedValuesAreExactButRecognisedValuesAreLoose() {
        Table t = table(H, new String[]{"A", "1", "", "PCE"}, new String[]{"B", "1", "", "Stk."}, new String[]{"C", "1", "", "box"});
        List<Issue> allowed = run(new AllowedValuesRule("unit", List.of("PCE", "STK")), t);
        assertEquals(2, allowed.size());
        assertEquals("'Stk.' is not an allowed value (allowed: PCE, STK)", allowed.get(0).message());
        assertTrue(allowed.get(0).isError());

        List<Issue> recognised = run(new RecognisedValuesRule("unit", List.of("PCE", "STK")), t);
        assertEquals(1, recognised.size());
        assertIssue(recognised.get(0), 4, "unit", "'box' is not a recognised value (expected e.g. PCE, STK)");
        assertTrue(recognised.stream().noneMatch(Issue::isError));
    }

    @Test
    void columnsExistRuleReportsErrorsBeforeWarningsAndOnlyOnce() {
        Table t = table(H, new String[]{"A"});
        List<Issue> issues = run(new ColumnsExistRule(Set.of("name"), Set.of("name", "colour")), t);
        assertEquals(2, issues.size(), issues.toString());
        assertIssue(issues.get(0), 1, "name", "Column not found in header (columns: code, price, date, unit)");
        assertTrue(issues.get(0).isError());
        assertEquals("colour", issues.get(1).column());
        assertTrue(!issues.get(1).isError());
    }

    @Test
    void rowWidthRuleWarnsOnlyForExtraNonBlankValues() {
        Table t = table(new String[]{"a", "b"}, new String[]{"1", "2", ""}, new String[]{"1", "2", "3"});
        List<Issue> issues = run(new RowWidthRule(), t);
        assertEquals(1, issues.size());
        assertEquals(3, issues.get(0).row());
        assertEquals("Row has 3 values but the header has 2 columns (check the delimiter or quotes)", issues.get(0).message());
    }

    @Test
    void columnRulesIgnoreMissingColumns() {
        Table t = table(H, new String[]{"A"});
        assertTrue(run(new RequiredRule("nope", Issue.Severity.ERROR), t).isEmpty());
        assertTrue(run(new NumberRule("nope", NumberRule.Constraint.POSITIVE), t).isEmpty());
    }

    @Test
    void ruleSetFactoryBuildsRulesInFixedOrder() {
        Config c = new Config();
        c.required().add("code");
        c.warnRequired().add("code");
        c.warnRequired().add("unit");
        c.unique().add("code");
        c.numbers().put("price", "positive");
        c.dates().put("date", "dd.MM.yyyy");
        c.allowed().put("unit", List.of("PCE"));
        c.warnAllowed().put("unit", List.of("PCE"));
        List<ValidationRule> rules = RuleSetFactory.fromConfig(c);
        List<Class<?>> expected = List.of(ColumnsExistRule.class, RowWidthRule.class, RequiredRule.class, RequiredRule.class,
                UniqueRule.class, NumberRule.class, DateRule.class, AllowedValuesRule.class, RecognisedValuesRule.class);
        assertEquals(expected, rules.stream().<Class<?>>map(Object::getClass).toList());
        assertEquals("unit", assertInstanceOf(RequiredRule.class, rules.get(3)).column());
    }
}
