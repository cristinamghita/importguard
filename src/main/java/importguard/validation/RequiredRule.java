package importguard.validation;

import importguard.model.Issue;

import java.util.List;

/** The value must not be blank. As an ERROR: "Required value is missing"; as a WARNING: "Value is missing". */
public final class RequiredRule extends ColumnRule {

    private final Issue.Severity severity;

    public RequiredRule(String column, Issue.Severity severity) {
        super(column);
        this.severity = severity;
    }

    @Override
    protected boolean checksBlankValues() {
        return true;
    }

    @Override
    protected void checkRaw(int row, String raw, List<Issue> issues) {
        if (raw.isBlank()) {
            issues.add(severity == Issue.Severity.ERROR
                    ? new Issue(row, column, "Required value is missing")
                    : Issue.warning(row, column, "Value is missing"));
        }
    }
}
