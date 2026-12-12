package tech.konnek.fastcrap.modules.scoring.internal;

/** The thread was interrupted while a file parsed: the run stops, the file is not scored as not parsed. */
final class ParseInterrupted extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    ParseInterrupted(String path, InterruptedException cause) {
        super("interrupted while parsing " + path, cause);
    }
}
