package importguard.controller;

/** Process exit codes. */
public final class ExitCode {

    /** No errors (warnings allowed), or help shown. */
    public static final int OK = 0;
    /** Validation found at least one error. */
    public static final int ISSUES = 1;
    /** Usage error, unreadable file or invalid rules file. */
    public static final int ERROR = 2;

    private ExitCode() {
    }
}
