package importguard.controller;

import importguard.cli.CliOptions;
import importguard.cli.CliParser;
import importguard.cli.UsageException;
import importguard.config.Config;
import importguard.config.DefaultRulesFactory;
import importguard.config.RulesFileParser;
import importguard.config.RulesFileWriter;
import importguard.detection.ColumnDetector;
import importguard.io.ReadOptions;
import importguard.io.TableReader;
import importguard.model.ColumnMapping;
import importguard.model.Issue;
import importguard.model.Table;
import importguard.util.AppInfo;
import importguard.validation.RoleCoverageCheck;
import importguard.validation.Validator;
import importguard.view.CsvReportWriter;
import importguard.view.ReportView;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller in the MVC sense: parses the command line, drives the model
 * (read → detect → validate), hands results to the {@link ReportView} and maps the outcome to an
 * {@link ExitCode}. It never prints anything itself.
 */
public final class ImportGuardController {

    private final ReportView view;

    public ImportGuardController(ReportView view) {
        this.view = view;
    }

    /** @return {@link ExitCode#OK}, {@link ExitCode#ISSUES} or {@link ExitCode#ERROR} */
    public int run(String[] args) {
        try {
            CliOptions options = CliParser.parse(args);
            if (options.help()) {
                view.showHelp();
                return ExitCode.OK;
            }
            List<Issue> issues = options.isRulesMode() ? runRulesMode(options) : runAutoMode(options);
            view.showIssues(issues);
            if (options.report() != null) {
                CsvReportWriter.write(options.report(), issues);
                view.showReportWritten(options.report());
            }
            return issues.stream().anyMatch(Issue::isError) ? ExitCode.ISSUES : ExitCode.OK;
        } catch (UsageException e) {
            view.showUsageError();
            return ExitCode.ERROR;
        } catch (NoSuchFileException e) {
            view.showFileNotFound(e.getFile());
            return ExitCode.ERROR;
        } catch (IOException | IllegalArgumentException e) {
            view.showError(e.getMessage());
            return ExitCode.ERROR;
        }
    }

    /** Validates with the rules from the user's rules file. */
    private List<Issue> runRulesMode(CliOptions options) throws IOException {
        view.showStart(options.file());
        Config config = RulesFileParser.load(options.rulesFile());
        Table table = TableReader.read(options.file(), new ReadOptions(config.delimiter(), config.header()));
        view.showTable(table);
        view.showRules(options.rulesFile());
        return Validator.validate(table, config);
    }

    /** Detects the columns, builds default rules from them and validates; optionally writes those rules. */
    private List<Issue> runAutoMode(CliOptions options) throws IOException {
        view.showStart(options.file());
        Table table = TableReader.read(options.file(), ReadOptions.auto());
        view.showTable(table);
        view.showRules(null);
        ColumnMapping mapping = ColumnDetector.detect(table, options.overrides());
        view.showMapping(table, mapping);
        Config config = DefaultRulesFactory.create(table, mapping);
        List<Issue> issues = new ArrayList<>(RoleCoverageCheck.missingRoles(table, mapping));
        issues.addAll(Validator.validate(table, config));
        if (options.suggestRules() != null) {
            writeSuggestedRules(options.file(), options.suggestRules(), config);
            view.showSuggestedRulesWritten(options.suggestRules());
        }
        return issues;
    }

    private static void writeSuggestedRules(Path file, Path target, Config config) throws IOException {
        String comment = "Rules suggested by " + AppInfo.NAME + " " + AppInfo.VERSION + " for " + file.getFileName()
                + "\nReview and adjust, then run: java -jar importguard.jar <file> " + target.getFileName();
        Files.writeString(target, RulesFileWriter.toRulesText(config, comment), StandardCharsets.UTF_8);
    }
}
