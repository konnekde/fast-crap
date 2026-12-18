package tech.konnek.fastcrap.modules.cli.internal;

/** The command line cannot be used; the message, when there is one, comes before the usage text. */
final class UsageException extends Exception {

    private static final long serialVersionUID = 1L;

    UsageException() {
        super();
    }

    UsageException(String message) {
        super(message);
    }

    UsageException(Throwable cause) {
        super(null, cause);
    }
}
