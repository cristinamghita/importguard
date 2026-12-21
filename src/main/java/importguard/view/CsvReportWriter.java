package importguard.view;

import importguard.model.Issue;
import importguard.util.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Writes issues as a UTF-8 CSV report, with a BOM so Excel opens it correctly. */
public final class CsvReportWriter {

    private CsvReportWriter() {
    }

    public static String render(List<Issue> issues) {
        StringBuilder sb = new StringBuilder("\uFEFFrow,column,severity,message\n");
        for (Issue i : issues) {
            sb.append(i.row()).append(',').append(Text.csvEscape(i.column())).append(',')
                    .append(i.severity()).append(',').append(Text.csvEscape(i.message())).append('\n');
        }
        return sb.toString();
    }

    public static void write(Path report, List<Issue> issues) throws IOException {
        Files.writeString(report, render(issues), StandardCharsets.UTF_8);
    }
}
