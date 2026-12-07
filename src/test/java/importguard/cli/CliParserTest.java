package importguard.cli;

import importguard.model.Role;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliParserTest {

    @Test
    void singleFileIsAutoMode() throws Exception {
        CliOptions o = CliParser.parse(new String[]{"products.csv"});
        assertFalse(o.help());
        assertFalse(o.isRulesMode());
        assertEquals(Path.of("products.csv"), o.file());
        assertNull(o.rulesFile());
        assertNull(o.report());
        assertNull(o.suggestRules());
        assertTrue(o.overrides().isEmpty());
    }

    @Test
    void twoFilesAreRulesModeAndOptionsAcceptBothSpellings() throws Exception {
        CliOptions o = CliParser.parse(new String[]{"--report=issues.csv", "p.csv", "p.rules"});
        assertTrue(o.isRulesMode());
        assertEquals(Path.of("p.rules"), o.rulesFile());
        assertEquals(Path.of("issues.csv"), o.report());

        CliOptions o2 = CliParser.parse(new String[]{"p.csv", "--report", "r.csv", "--suggest-rules", "s.rules"});
        assertEquals(Path.of("r.csv"), o2.report());
        assertEquals(Path.of("s.rules"), o2.suggestRules());
    }

    @Test
    void mapOverridesAreParsedTrimmedAndImmutable() throws Exception {
        CliOptions o = CliParser.parse(new String[]{"p.csv", "--map", "price= Preis netto ", "--map=unit=ME"});
        assertEquals(Map.of(Role.PRICE, "Preis netto", Role.UNIT, "ME"), o.overrides());
        assertThrows(UnsupportedOperationException.class, () -> o.overrides().put(Role.CODE, "x"));
    }

    @Test
    void helpWinsAndStopsParsing() throws Exception {
        assertTrue(CliParser.parse(new String[]{"-h"}).help());
        assertTrue(CliParser.parse(new String[]{"a", "b", "c", "--help", "--bogus"}).help());
    }

    @Test
    void wrongPositionalCountIsAUsageError() {
        assertThrows(UsageException.class, () -> CliParser.parse(new String[0]));
        assertThrows(UsageException.class, () -> CliParser.parse(new String[]{"a", "b", "c"}));
        assertThrows(UsageException.class, () -> CliParser.parse(new String[]{"--report", "r.csv"}));
    }

    @Test
    void invalidOptionsHaveTheOriginalMessages() {
        assertMessage("Unknown option --colour", "p.csv", "--colour");
        assertMessage("--report needs a value", "p.csv", "--report");
        assertMessage("--map needs a value", "p.csv", "--map");
        assertMessage("--map expects role=Header, e.g. --map \"price=Preis netto\"", "p.csv", "--map", "price=");
        assertMessage("--map expects role=Header, e.g. --map \"price=Preis netto\"", "p.csv", "--map", "=Preis");
        assertMessage("--map and --suggest-rules only work in auto mode (without a rules file)",
                "p.csv", "p.rules", "--map", "price=Preis");
        assertMessage("--map and --suggest-rules only work in auto mode (without a rules file)",
                "p.csv", "p.rules", "--suggest-rules", "s.rules");
        assertThrows(IllegalArgumentException.class, () -> CliParser.parse(new String[]{"p.csv", "--map", "colour=x"}));
    }

    @Test
    void builderProducesEqualValueObjects() {
        CliOptions a = CliOptions.builder().file(Path.of("x")).override(Role.CODE, "Nr").build();
        CliOptions b = CliOptions.builder().file(Path.of("x")).override(Role.CODE, "Nr").build();
        assertEquals(a, b);
    }

    private static void assertMessage(String expected, String... args) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> CliParser.parse(args));
        assertEquals(expected, e.getMessage());
    }
}
