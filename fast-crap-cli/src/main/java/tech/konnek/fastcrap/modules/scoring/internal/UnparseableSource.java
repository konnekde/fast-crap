package tech.konnek.fastcrap.modules.scoring.internal;

/** A source file the parser cannot read: where its first error is, and why. */
public final class UnparseableSource extends Exception {

    private static final long serialVersionUID = 1L;

    private final int line;

    private final int column;

    public UnparseableSource(Position at, String reason) {
        this(at, reason, null);
    }

    public UnparseableSource(Position at, String reason, Throwable cause) {
        super(reason, cause);
        this.line = at.line();
        this.column = at.column();
    }

    public Position at() {
        return new Position(line, column);
    }
}
