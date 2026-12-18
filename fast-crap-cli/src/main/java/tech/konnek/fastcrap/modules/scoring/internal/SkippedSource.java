package tech.konnek.fastcrap.modules.scoring.internal;

/** A source file fast-crap reads by its extension but not by its content; scoring skips it with a warning. */
public final class SkippedSource extends Exception {

    private static final long serialVersionUID = 1L;

    public SkippedSource(String reason) {
        super(reason);
    }
}
