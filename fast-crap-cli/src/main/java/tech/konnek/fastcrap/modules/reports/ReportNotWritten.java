package tech.konnek.fastcrap.modules.reports;

import java.io.IOException;
import java.nio.file.Path;

/** A report file could not be written; the message is the one the user reads. */
public final class ReportNotWritten extends IOException {

    private static final long serialVersionUID = 1L;

    public ReportNotWritten(Path file, IOException cause) {
        super("fast-crap: cannot write %s (%s)".formatted(file, cause), cause);
    }
}
