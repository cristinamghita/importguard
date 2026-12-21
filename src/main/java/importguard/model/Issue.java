package importguard.model;

/**
 * One problem found in the input file.
 *
 * @param row      spreadsheet-style row number (the header is row 1 when the file has one)
 * @param column   column name, or "-" when the issue is not tied to a column
 * @param message  human-readable description
 * @param severity ERROR issues fail the check (exit code 1); WARNING issues are only reported
 */
public record Issue(int row, String column, String message, Severity severity) {

    public enum Severity { ERROR, WARNING }

    public Issue(int row, String column, String message) {
        this(row, column, message, Severity.ERROR);
    }

    public static Issue warning(int row, String column, String message) {
        return new Issue(row, column, message, Severity.WARNING);
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }
}
