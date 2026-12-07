package importguard.cli;

/** The command line has the wrong number of positional arguments; the caller shows the usage text. */
public final class UsageException extends Exception {

    private static final long serialVersionUID = 1L;

    public UsageException(String message) {
        super(message);
    }
}
