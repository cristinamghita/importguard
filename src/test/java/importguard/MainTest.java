package importguard;

import importguard.testsupport.TestData;
import importguard.testsupport.XlsxTestWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    @TempDir
    Path dir;

    private record Run(int code, String out, String err) {
    }

    private Run run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = Main.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private Path write(String name, String content) throws Exception {
        Path p = dir.resolve(name);
        Files.writeString(p, content, StandardCharsets.UTF_8);
        return p;
    }

    @Test
    void rulesModeKeepsWorkingAndWritesReport() throws Exception {
        Path csv = write("products.csv", TestData.PRODUCTS_CSV);
        Path rules = write("products.rules", TestData.PRODUCTS_RULES);
        Path report = dir.resolve("issues.csv");
        Run r = run(csv.toString(), rules.toString(), "--report", report.toString());
        assertEquals(1, r.code, r.out + r.err);
        assertTrue(r.out.contains("Found 5 errors and 0 warnings."), r.out);
        String rep = Files.readString(report, StandardCharsets.UTF_8);
        assertTrue(rep.startsWith("\uFEFFrow,column,severity,message"));
        assertEquals(6, rep.strip().split("\n").length);
    }

    @Test
    void rulesModeAcceptsXlsx() throws Exception {
        Path xlsx = dir.resolve("p.xlsx");
        XlsxTestWriter.write(xlsx, XlsxTestWriter.exampleRows());
        Path rules = write("x.rules", "required=Item No.,Description\nunique=Item No.\nnumber.Unit Price=positive\n");
        Run r = run(xlsx.toString(), rules.toString());
        assertEquals(1, r.code, r.out + r.err);
        assertTrue(r.out.contains("Found 2 errors"), r.out);
    }

    @Test
    void autoModeWithMapOverrideAndSuggestRules() throws Exception {
        Path csv = write("map.csv", """
                Code;Name;Preis;Aktionspreis;Einheit
                A-1;Schraube;0,42;0,35;Stk
                A-2;Mutter;0,12;0,00;Stk
                """);
        Run plain = run(csv.toString());
        assertEquals(0, plain.code, plain.out + plain.err);

        Path suggested = dir.resolve("out.rules");
        Run mapped = run(csv.toString(), "--map", "price=Aktionspreis", "--suggest-rules", suggested.toString());
        assertEquals(1, mapped.code, mapped.out + mapped.err);
        assertTrue(mapped.out.contains("set with --map"), mapped.out);
        assertTrue(mapped.out.contains("Must be positive ('0,00')"), mapped.out);

        String rules = Files.readString(suggested);
        assertTrue(rules.contains("delimiter=;"), rules);
        assertTrue(rules.contains("number.Aktionspreis=positive"), rules);
        Run again = run(csv.toString(), suggested.toString());
        assertEquals(1, again.code, again.out + again.err);
        assertTrue(again.out.contains("Must be positive ('0,00')"), again.out);
    }

    @Test
    void usageAndErrorsReturnExitCode2() throws Exception {
        assertEquals(2, run().code);
        assertEquals(2, run(dir.resolve("missing.csv").toString()).code);
        Path csv = write("a.csv", "code,name,price\nA,B,1\n");
        assertEquals(2, run(csv.toString(), "--map", "colour=x").code);
        assertEquals(2, run(csv.toString(), "--map", "price=nope").code);
        assertEquals(0, run("--help").code);
    }
}
