package tech.konnek.fastcrap.modules.scoring.internal;

/** A coverage report that is not well formed; the message is the cause shown to the user. */
public final class UnreadableReport extends Exception {

    private static final long serialVersionUID = 1L;

    public UnreadableReport(String cause) {
        super(cause);
    }

    public UnreadableReport(String cause, Throwable underlying) {
        super(cause, underlying);
    }
}
